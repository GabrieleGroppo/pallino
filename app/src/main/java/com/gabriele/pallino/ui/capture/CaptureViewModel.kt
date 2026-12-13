package com.gabriele.pallino.ui.capture

import com.gabriele.pallino.logic.tagsIn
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
import com.gabriele.pallino.data.ai.AiEngine
import com.gabriele.pallino.data.ai.AiTidy
import com.gabriele.pallino.logic.tasks.Tidied
import com.gabriele.pallino.logic.tasks.TidyResult
import com.gabriele.pallino.logic.tasks.TidyTask
import com.gabriele.pallino.logic.tasks.TaskField
import com.gabriele.pallino.logic.tasks.textOnAdd
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted.Companion.Eagerly
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update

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
    /** AI can tidy a task now (Tidy on the bar): the model picked is on the phone, or the cloud has a key. */
    val tidyReady: Boolean = false,
    /** The task being tidied, as it was written when Tidy was tapped; null when none is. */
    val tidying: String? = null,
    /** [tidying] went to the cloud (Google AI Studio), not to the model on the phone. */
    val tidyInCloud: Boolean = false,
) {
    /** [task] with its person as the space knows them ("@anna" for Anna Maria, "@ada" for you), you when it says nobody. */
    fun withPerson(task: Task): Task = space?.let { task.copy(who = personFor(it, preferences.firstName, task.who).ifEmpty { ME }) } ?: task
}

sealed interface CaptureAction {
    data class SpacePicked(val space: SpaceId) : CaptureAction
    /** The next space ([step] 1) or the previous one (-1), going round. */
    data class SpaceStepped(val step: Int) : CaptureAction
    /**
     * A task written on Add; an "&project" in it is the project, made if the space doesn't have it. [written] is what
     * was typed; [tidied], that [task] is already what Tidy made of it, so it isn't tidied again as it is saved.
     */
    data class TaskWritten(
        val task: Task, val projectToken: String?, val written: String? = null, val tidied: Boolean = false,
        /** Written for a note: the task is its, a block of it there. */
        val forNote: NoteTarget? = null,
    ) : CaptureAction
    /**
     * Tidy, on what is [written], read by the rules as [rules] (with [projectToken], the "&project" not made yet):
     * the AI's reading takes its place on Add, in the field ([textOnAdd]), and in the space and project the AI puts it
     * in, all of it to be changed as any task written; [CaptureState.asWritten] keeps the task as it was.
     */
    data class Tidy(val written: String, val rules: Task, val projectToken: String? = null) : CaptureAction
    /** Tidy's other way: the task back as it was written, in its space and project ([CaptureState.asWritten]). */
    data object AsWritten : CaptureAction
    /** The wait for the AI given up: the task stays as written. */
    data object TidyDismissed : CaptureAction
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
    /** Tidies tasks with AI; none where there is no AI. */
    private val tidy: TidyTask? = null,
    /**
     * Where a task saved is tidied when Profile says so: the app's, as Add may be closed by then (the toast with Undo
     * comes all the same). The ViewModel's own when none is given.
     */
    private val background: CoroutineScope? = null,
    /** What "today" and "tomorrow" are in tasks heard: the same day Tidy reads them on. */
    private val clock: java.time.Clock = java.time.Clock.systemDefaultZone(),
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

    /** Tidy: the task being tidied ([busy], as written), and where. */
    private data class Tidying(val busy: String? = null, val inCloud: Boolean = false)
    private val tidying = MutableStateFlow(Tidying())
    private var tidyJob: Job? = null
    /** The last task tidied, and what the AI made of it: tapped again after As written, it needs no AI. */
    private var lastTidied: Pair<CaptureAction.Tidy, Tidied>? = null

    /** False at first, so Add doesn't wait for the models on the phone to be looked at. */
    private val tidyReady = (tidy?.observeReady() ?: flowOf(false)).stateIn(viewModelScope, Eagerly, false)

    private val tidyState = combine(tidying, tidyReady) { t, ready -> t to ready }

    val uiState: StateFlow<CaptureUiState> = combine(lists, settings.observeCapturePreferences(), webPreview, tidyState) { l, prefs, web, tidy ->
        val space = l.spaces.firstOrNull { it.id == prefs.currentSpace } ?: l.spaces.firstOrNull()
        val (t, ready) = tidy
        CaptureUiState(
            isLoading = false, spaces = l.spaces, space = space, projects = l.projects.filter { it.space == space?.id },
            placeNames = l.places, notes = l.notes, preferences = prefs,
            tags = space?.let { tagsIn(it.id, l.tasks, l.notes) }.orEmpty(),
            bookmarkUrl = web.url, bookmarkPreview = web.page, bookmarkLoading = web.busy, bookmarkFailed = web.failed,
            tidyReady = ready, tidying = t.busy, tidyInCloud = t.inCloud,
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
        when (action) {
            is CaptureAction.Tidy -> return tidyNow(action)
            CaptureAction.AsWritten -> return asWritten()
            CaptureAction.TidyDismissed -> {
                tidyJob?.cancel()
                tidying.value = Tidying()
                return
            }
            else -> Unit
        }
        val s = uiState.value
        viewModelScope.launch {
            when (action) {
                is CaptureAction.SpacePicked -> settings.setCurrentSpace(action.space)
                is CaptureAction.SpaceStepped -> {
                    val i = s.spaces.indexOfFirst { it.id == s.space?.id }
                    if (s.spaces.isNotEmpty()) settings.setCurrentSpace(s.spaces[(i + action.step + s.spaces.size) % s.spaces.size].id)
                }
                is CaptureAction.TaskWritten -> {
                    // what was tidied went with the task, and anything still being tidied is for words now gone
                    tidyJob?.cancel()
                    tidying.value = Tidying()
                    val saved = saving.withLock { save(withProject(action.task, action.projectToken)) }
                    action.forNote?.let { notes.addTaskBlock(it.note, it.at, saved.id) }
                    if (!action.tidied && action.written != null) tidyOnSave(saved, action.written, s.placeNames)
                }
                is CaptureAction.NoteWritten -> saving.withLock { notes.add(action.note) }
                is CaptureAction.TasksHeard -> s.space?.let { space ->
                    action.texts.forEach { text ->
                        val parse = TaskParse(text, s.placeNames, java.time.LocalDateTime.now(clock), s.preferences.dayParts)
                        tidyOnSave(save(withProject(parse.toTask(space.id), parse.projectToken)), text, s.placeNames)
                    }
                }
                is CaptureAction.PreviewBookmark, CaptureAction.ClearBookmarkPreview, is CaptureAction.Tidy,
                CaptureAction.AsWritten, CaptureAction.TidyDismissed -> Unit
            }
        }
    }

    /** A task for someone new, in a space with no room for them, is saved for nobody; the user is told. Returns it as saved. */
    private suspend fun save(task: Task): Task {
        val saved = tasks.add(task)
        if (task.who.isNotEmpty() && saved.who.isEmpty()) messages.show("$PEOPLE_FULL. Saved for nobody")
        return saved
    }

    /**
     * Tidy: the AI's reading of what is written, while Add waits for it with Pallino thinking; then it is the task
     * on Add ([tidied]). Words changed meanwhile are the user's, and the reading is for words gone.
     */
    private fun tidyNow(action: CaptureAction.Tidy) {
        val use = tidy ?: return
        tidyJob?.cancel()
        lastTidied?.takeIf { it.first == action }?.let { (_, done) ->
            tidying.value = Tidying()
            return tidied(done, use)
        }
        tidying.value = Tidying(busy = action.written)
        tidyJob = viewModelScope.launch {
            val inCloud = use.engine() == AiEngine.Cloud
            tidying.update { if (it.busy == action.written) it.copy(inCloud = inCloud) else it }
            val result = use(action.written, action.rules, uiState.value.placeNames, action.projectToken)
            ensureActive()
            tidying.value = Tidying()
            when (result) {
                is TidyResult.Done -> {
                    lastTidied = action to result.tidied
                    if (draft.isNote || draft.text.text != action.written) return@launch
                    tidied(result.tidied, use)
                }
                is TidyResult.Problem -> messages.show(tidyProblem(result.reason))
            }
        }
    }

    /**
     * The AI's reading of the task on Add made the task there: its words in the field (a step of Undo), and Add in the
     * space and project the AI put it in. A toast says so, with the way back ([asWritten]).
     */
    private fun tidied(done: Tidied, use: TidyTask) {
        if (done.disagreements.isEmpty() && !done.retitled) return messages.show("Already tidy: the AI reads it as written")
        val s = uiState.value
        val was = CaptureState.AsWritten(draft.text, s.space?.id, draft.projectId)
        draft.text = draft.text.withText(done.textOnAdd(s.placeNames, use.now(), s.preferences.dayParts))
        draft.asWritten = was
        val moved = done.movesProject(aiWins = true)
        val space = done.aiSpace?.takeIf { TaskField.Space in done.disagreements }
        if (moved) draft.projectId = done.aiProject
        if (space != null) viewModelScope.launch { settings.setCurrentSpace(space) }
        val where = listOfNotNull(done.ai.space.takeIf { space != null }, done.ai.project.takeIf { moved && done.aiProject != null })
        messages.show((listOf("Tidied") + where.joinToString(" › ").ifEmpty { null }).filterNotNull().joinToString(" · in "), "As written") { asWritten() }
    }

    /** The task on Add back as it was written, in its space and project, before Tidy. */
    private fun asWritten() {
        val was = draft.asWritten ?: return
        draft.asWritten = null
        draft.text = was.text
        draft.projectId = was.project
        if (was.space != null && was.space != uiState.value.space?.id) viewModelScope.launch { settings.setCurrentSpace(was.space) }
    }

    /**
     * Profile → Tidy as tasks are saved: [saved] tidied in the background, once the AI has read [written]; a toast
     * says what it became, with Undo. A task changed meanwhile is left as it is: the change is the user's. Only the
     * problems the user can do something about are told (a key, a model); the others leave the task as written.
     */
    private fun tidyOnSave(saved: Task, written: String, places: List<String>) {
        val use = tidy ?: return
        (background ?: viewModelScope).launch {
            if (!use.onSave()) return@launch
            val done = when (val result = use(written, saved, places)) {
                is TidyResult.Done -> result.tidied
                is TidyResult.Problem -> {
                    if (result.reason in TOLD_ON_SAVE) messages.show("Not tidied. " + tidyProblem(result.reason))
                    return@launch
                }
            }
            val tidied = done.applyTo(saved, use.aiWins())
            if (tidied == saved || tasks.getTask(saved.id) != saved) return@launch
            tasks.update(tidied)
            // as it was kept (a repeat moved to another day starts again from it), for Undo to know it untouched
            val kept = tasks.getTask(saved.id) ?: return@launch
            // put in another space: where it went, as it is no longer in the one Add was on
            val moved = done.ai.space?.takeIf { kept.space != saved.space }?.let { " · in $it" }.orEmpty()
            messages.show("Tidied: ${kept.title}$moved", "Undo") {
                if (tasks.getTask(saved.id) == kept) tasks.update(saved)
            }
        }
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
        /** What, failing as a task is saved, is worth a toast: what the user can set right in Profile. */
        private val TOLD_ON_SAVE = setOf(AiTidy.ModelMissing, AiTidy.KeyMissing, AiTidy.KeyRejected, AiTidy.RateLimited)

        fun factory(container: AppContainer) = viewModelFactory {
            initializer {
                CaptureViewModel(
                    container.tasks, container.notes, container.spaces, container.projects, container.places, container.settings,
                    container.messages, container.bookmarkPreviews, container.drafts, container.readPhotoText, container.attachments,
                    container.tidyTask, container.appScope,
                )
            }
        }
    }
}

/** Why a task couldn't be tidied, as the toast says it. */
internal fun tidyProblem(reason: AiTidy): String = when (reason) {
    AiTidy.ModelMissing -> "The selected model is not downloaded. Download it in Profile → AI."
    AiTidy.Unavailable -> "AI is unavailable on this device."
    is AiTidy.InputTooLong -> "Too long to tidy: AI takes up to ${reason.maxUtf8Bytes} UTF-8 bytes."
    AiTidy.InvalidResponse -> "The AI's answer didn't fit the task. It stays as written; try again."
    AiTidy.KeyMissing -> "Tidy runs in the cloud: add your Google AI Studio key in Profile → AI."
    AiTidy.KeyRejected -> "Google AI Studio didn't accept your key. Change it in Profile → AI."
    AiTidy.RateLimited -> "Your Google AI Studio key is over its quota for now. Try again later."
    AiTidy.Offline -> "Couldn't reach Google AI Studio. Check the connection and try again."
    is AiTidy.Success, AiTidy.Failed -> "Couldn't tidy the task. It stays as written."
}
