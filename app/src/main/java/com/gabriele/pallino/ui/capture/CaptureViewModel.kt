package com.gabriele.pallino.ui.capture

import com.gabriele.pallino.logic.notes.ReadPhotoText
import com.gabriele.pallino.logic.notes.imageLine
import com.gabriele.pallino.data.attachments.AttachmentRepository
import com.gabriele.pallino.data.ai.PhotoReading
import com.gabriele.pallino.ui.notes.photoReadingMessage
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.gabriele.pallino.AppContainer
import com.gabriele.pallino.data.projects.AddProjectResult
import com.gabriele.pallino.ui.common.Messages
import com.gabriele.pallino.ui.spaces.PEOPLE_FULL
import com.gabriele.pallino.ui.spaces.PROJECTS_FULL
import com.gabriele.pallino.data.ME
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.Project
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.notes.NoteRepository
import com.gabriele.pallino.data.places.PlaceRepository
import com.gabriele.pallino.data.projects.ProjectRepository
import com.gabriele.pallino.data.settings.CapturePreferences
import com.gabriele.pallino.data.settings.SettingsRepository
import com.gabriele.pallino.data.spaces.SpaceRepository
import com.gabriele.pallino.data.tasks.TaskRepository
import com.gabriele.pallino.logic.TaskParse
import com.gabriele.pallino.logic.personFor
import androidx.compose.runtime.snapshotFlow
import com.gabriele.pallino.data.capture.CaptureDraftRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import com.gabriele.pallino.data.bookmarks.BookmarkPreview
import com.gabriele.pallino.data.bookmarks.BookmarkPreviewRepository
import com.gabriele.pallino.logic.bookmarks.BookmarkMarkdown

data class CaptureUiState(
    val isLoading: Boolean = true,
    val spaces: List<Space> = emptyList(),
    /** The space being written to. */
    val space: Space? = null,
    /** Its projects. */
    val projects: List<Project> = emptyList(),
    val placeNames: List<String> = emptyList(),
    /** Every note, for the template shortcuts ("@name"). */
    val notes: List<Note> = emptyList(),
    /** The tags of the space's tasks and notes, the most used first: what the Tags quick toggle offers. */
    val tags: List<String> = emptyList(),
    val preferences: CapturePreferences = CapturePreferences(),
    val bookmarkUrl: String? = null,
    val bookmarkPreview: BookmarkPreview? = null,
    val bookmarkLoading: Boolean = false,
    /** The preview of [bookmarkUrl] couldn't be had (offline, no such site): the link can be saved all the same. */
    val bookmarkFailed: Boolean = false,
) {
    /** [task] with its person as the space knows them ("@anna" for Anna Maria, "@ada" for you), you when it says nobody. */
    fun withPerson(task: Task): Task = space?.let { task.copy(who = personFor(it, preferences.firstName, task.who).ifEmpty { ME }) } ?: task
}

sealed interface CaptureAction {
    data class SpacePicked(val space: SpaceId) : CaptureAction
    /** The next space ([step] 1) or the previous one (-1), going round. */
    data class SpaceStepped(val step: Int) : CaptureAction
    /** A task written on Add; an "&project" in it is the project, made if the space doesn't have it. */
    data class TaskWritten(val task: Task, val projectToken: String?) : CaptureAction
    data class NoteWritten(val note: Note) : CaptureAction
    /**
     * The site's preview for [url]: [asked] with a tap, or not when a link was pasted or the address left, and then
     * only for an address that looks complete and has no preview yet: none while it is typed.
     */
    data class PreviewBookmark(val url: String, val asked: Boolean = true) : CaptureAction
    data object ClearBookmarkPreview : CaptureAction
    /** Tasks heard by voice, as written: each is parsed like a typed one. */
    data class TasksHeard(val texts: List<String>) : CaptureAction
}

/** The tags used in [space] by its tasks and notes (not templates), the most used first, as first written. */
internal fun tagsIn(space: SpaceId, tasks: List<Task>, notes: List<Note>): List<String> =
    (tasks.filter { it.space == space }.flatMap { it.tags } + notes.filter { it.space == space && !it.isTemplate }.flatMap { it.tags })
        .groupBy { it.lowercase() }.values
        .sortedByDescending { it.size }
        .map { it.first() }

/** How long after the last key what is written goes to disk: a moment, as the app can be closed at any time. */
private const val DRAFT_PAUSE_MS = 300L

/** Add: where what is written goes, and what is needed to write it (projects, places, people, templates). */
class CaptureViewModel(
    private val tasks: TaskRepository,
    private val notes: NoteRepository,
    spaces: SpaceRepository,
    private val projects: ProjectRepository,
    places: PlaceRepository,
    private val settings: SettingsRepository,
    private val messages: Messages,
    private val bookmarkPreviews: BookmarkPreviewRepository? = null,
    private val drafts: CaptureDraftRepository? = null,
    /** Reads the text of a photo into the note; none in tests that don't need it. */
    private val readPhotoText: ReadPhotoText? = null,
    /** Keeps the pictures put in a note; none in tests that don't need it. */
    private val attachments: AttachmentRepository? = null,
) : ViewModel() {
    /** What is being written: here it outlasts the screen, which is built again when the phone turns. */
    val draft = CaptureState()

    private data class WebPreview(val url: String? = null, val page: BookmarkPreview? = null, val busy: Boolean = false, val failed: Boolean = false)
    private val webPreview = MutableStateFlow(WebPreview())
    private var previewJob: Job? = null
    private val lists = combine(tasks.observeTasks(), notes.observeNotes(), spaces.observeSpaces(), projects.observeProjects(), places.observePlaces()) {
        taskList, noteList, spaceList, projectList, placeList -> Lists(taskList, noteList, spaceList, projectList, placeList.map { it.name })
    }

    private data class Lists(val tasks: List<Task>, val notes: List<Note>, val spaces: List<Space>, val projects: List<Project>, val places: List<String>)

    val uiState: StateFlow<CaptureUiState> = combine(lists, settings.observeCapturePreferences(), webPreview) { l, prefs, web ->
        val space = l.spaces.firstOrNull { it.id == prefs.currentSpace } ?: l.spaces.firstOrNull()
        CaptureUiState(
            isLoading = false, spaces = l.spaces, space = space, projects = l.projects.filter { it.space == space?.id },
            placeNames = l.places, notes = l.notes, preferences = prefs,
            tags = space?.let { tagsIn(it.id, l.tasks, l.notes) }.orEmpty(),
            bookmarkUrl = web.url, bookmarkPreview = web.page, bookmarkLoading = web.busy, bookmarkFailed = web.failed,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CaptureUiState())

    /** Held while what was written goes to the database: taken at once, as saving starts before Add is emptied. */
    private val saving = Mutex()

    init {
        if (drafts != null) viewModelScope.launch { keepDraftIn(drafts) }
    }

    /**
     * Finds the draft the app was left with, then keeps [drafts] in step with what is written: a pause after the last
     * key, so as not to write at each of them, but at once when it is emptied, or a note just saved could come back. That
     * waits for [saving]: closed halfway, the app finds a saved note's words again, and doesn't lose them. Words written
     * while it was being read win. With no one here yet, or the data erased, there is nothing to find.
     */
    private suspend fun keepDraftIn(drafts: CaptureDraftRepository) {
        if (settings.getSettings().hasUser) drafts.read()?.takeIf { draft.saved().isEmpty }?.let(draft::restore)
        snapshotFlow { draft.saved() }.collectLatest { written ->
            if (written.isEmpty) saving.withLock { drafts.clear() }
            else {
                delay(DRAFT_PAUSE_MS)
                drafts.write(written)
            }
        }
    }

    fun onAction(action: CaptureAction) {
        if (action is CaptureAction.PreviewBookmark) {
            previewBookmark(action)
            return
        }
        if (action == CaptureAction.ClearBookmarkPreview) {
            previewJob?.cancel()
            webPreview.value = WebPreview()
            return
        }
        val s = uiState.value
        viewModelScope.launch {
            when (action) {
                is CaptureAction.SpacePicked -> settings.setCurrentSpace(action.space)
                is CaptureAction.SpaceStepped -> {
                    val i = s.spaces.indexOfFirst { it.id == s.space?.id }
                    if (s.spaces.isNotEmpty()) settings.setCurrentSpace(s.spaces[(i + action.step + s.spaces.size) % s.spaces.size].id)
                }
                is CaptureAction.TaskWritten -> saving.withLock { save(withProject(action.task, action.projectToken)) }
                is CaptureAction.NoteWritten -> saving.withLock { notes.add(action.note) }
                is CaptureAction.TasksHeard -> s.space?.let { space ->
                    action.texts.forEach { text ->
                        val parse = TaskParse(text, s.placeNames, dayParts = s.preferences.dayParts)
                        save(withProject(parse.toTask(space.id), parse.projectToken))
                    }
                }
                is CaptureAction.PreviewBookmark, CaptureAction.ClearBookmarkPreview -> Unit
            }
        }
    }

    /** A task for someone new, in a space with no room for them, is saved for nobody; the user is told. */
    private suspend fun save(task: Task) {
        val saved = tasks.add(task)
        if (task.who.isNotEmpty() && saved.who.isEmpty()) messages.show("$PEOPLE_FULL. Saved for nobody")
    }

    /** The task goes in its project; with no room for a new one it is saved all the same, and the user is told. */
    private suspend fun withProject(task: Task, token: String?): Task {
        if (token == null) return task
        return when (val result = projects.resolve(task.space, token)) {
            is AddProjectResult.Added -> task.copy(projectId = result.project.id)
            AddProjectResult.Full -> task.also { messages.show("$PROJECTS_FULL. Saved without a project") }
        }
    }

    private fun previewBookmark(action: CaptureAction.PreviewBookmark) {
        val url = BookmarkMarkdown.url(action.url)
        if (!action.asked && (url == null || !BookmarkMarkdown.looksComplete(url) || url == webPreview.value.url)) return
        previewJob?.cancel()
        if (url == null) {
            webPreview.value = WebPreview()
            return
        }
        webPreview.value = WebPreview(url = url, busy = true)
        previewJob = viewModelScope.launch {
            val page = bookmarkPreviews?.preview(url)
            ensureActive()
            webPreview.value = WebPreview(url, page, failed = page == null)
        }
    }

    /** Whether a picture can be put in the note being written ([addPicture]). */
    val canAddPictures: Boolean get() = attachments != null

    /**
     * Keeps the picture at [uri] (one the user picked) and gives the line that shows it in the note being written, or
     * null. Not saved yet, the note doesn't hold it: a picture no note shows is forgotten after a few days.
     */
    suspend fun addPicture(uri: String): String? = attachments?.addImage(uri)?.let { imageLine(it.file) }

    /** The text of the photo at [uri] (one the user picked), to write in the note; null when none came, and why is told. */
    suspend fun readPhoto(uri: String): String? {
        val reading = readPhotoText?.invoke(uri) ?: PhotoReading.Unavailable
        photoReadingMessage(reading)?.let { messages.show(it) }
        return (reading as? PhotoReading.Read)?.text
    }

    companion object {
        fun factory(container: AppContainer) = viewModelFactory {
            initializer {
                CaptureViewModel(
                    container.tasks, container.notes, container.spaces, container.projects, container.places, container.settings,
                    container.messages, container.bookmarkPreviews, container.drafts, container.readPhotoText, container.attachments,
                )
            }
        }
    }
}
