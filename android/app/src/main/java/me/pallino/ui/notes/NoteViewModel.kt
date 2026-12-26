package me.pallino.ui.notes

import me.pallino.data.projects.AddProjectResult
import me.pallino.data.settings.SettingsRepository
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import me.pallino.AppContainer
import me.pallino.data.Note
import me.pallino.data.NoteId
import me.pallino.data.Project
import me.pallino.data.ProjectId
import me.pallino.data.Space
import me.pallino.data.SpaceId
import me.pallino.data.notes.NoteRepository
import me.pallino.data.notes.NoteCursor
import me.pallino.data.notes.NoteCursorRepository
import me.pallino.data.notes.NoteMode
import me.pallino.data.notes.NoteModeRepository
import me.pallino.data.projects.ProjectRepository
import me.pallino.data.spaces.SpaceRepository
import me.pallino.data.tasks.TaskRepository
import me.pallino.data.trash.TrashRepository
import me.pallino.data.tasks.Proposed
import me.pallino.data.ai.AiEngine
import me.pallino.data.ai.AiExtraction
import me.pallino.logic.notes.NotePlaces
import me.pallino.logic.notes.callsUp
import me.pallino.logic.notes.mergeText
import me.pallino.logic.notes.inNoProject
import me.pallino.logic.notes.inProject
import me.pallino.logic.notes.projectOfNote
import me.pallino.logic.notes.ExtractNoteTasks
import me.pallino.logic.notes.ReadPhotoText
import me.pallino.data.ai.PhotoReading
import me.pallino.logic.notes.NoteExtraction
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import me.pallino.logic.withTagsWritten
import me.pallino.logic.writtenTags
import me.pallino.ui.common.Messages
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onEach
import me.pallino.data.blobs.BlobRepository
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import me.pallino.logic.notes.imageLine
import me.pallino.logic.notes.imageFiles
import me.pallino.data.attachments.Picture
import me.pallino.data.attachments.AttachmentRepository
import me.pallino.data.Task
import me.pallino.data.TaskId
import me.pallino.logic.TaskParse
import me.pallino.logic.autoTitle
import me.pallino.logic.plainText
import me.pallino.logic.notes.taskLinesIn
import me.pallino.logic.notes.TaskLine
import me.pallino.data.capTags
import java.time.Clock
import java.time.LocalDateTime

data class NoteUiState(
    val isLoading: Boolean = true,
    /** null once loaded: the note isn't there (deleted, merged away). */
    val note: Note? = null,
    val space: Space? = null,
    /** Every space, the projects of the note's own, and the one it is in. */
    val spaces: List<Space> = emptyList(),
    val projects: List<Project> = emptyList(),
    val project: Project? = null,
    val linkedTasks: List<Task> = emptyList(),
    /** The tasks "Extract tasks" proposes, while its sheet is open. */
    val candidates: List<Proposed>? = null,
    val extracting: Boolean = false,
    /** The note being extracted has gone to the cloud, not the phone's model or the rules. */
    val extractingInCloud: Boolean = false,
    val extractionProblem: AiExtraction? = null,
    val extractionStale: Boolean = false,
    /**
     * The note as it is shown and edited: with the tags older versions kept apart written in it ([withTagsWritten]), but
     * those that call up a project. Read off the main thread.
     */
    val shown: Note? = null,
    /** The sizes of the pictures the note shows, by file name: the preview keeps their room before reading them. */
    val pictures: Map<String, Picture> = emptyMap(),
    /** Where the cursor was left in the note, on this phone: writing goes on from there. */
    val cursor: NoteCursor? = null,
    /** Whether it is locked, chosen on this phone; null until it is read. */
    val mode: NoteMode? = null,
    /** The changes made elsewhere that the text being written hasn't taken in yet, in the order they came. */
    val joined: List<JoinedText> = emptyList(),
)

/**
 * The note was changed elsewhere (the sync, another page) while it was being written here: the text, [from], is [to] with
 * that change. [nth] tells one from the next.
 */
data class JoinedText(val nth: Int, val from: String, val to: String)

/** [text], written on from the first one's, with these changes in: each goes on from the one before. */
internal fun List<JoinedText>.takenIn(text: String): String = fold(text) { t, j -> mergeText(j.from, t, j.to) }

sealed interface NoteAction {
    /**
     * The text was changed in the editor; a name taken from the text follows it. Kept as a draft and saved after a
     * pause in writing ([SAVE_PAUSE_MS]), or at once before anything else is done with the note.
     */
    data class Edited(val body: String, /** The last [JoinedText] the page has taken in. */ val joined: Int = 0) : NoteAction
    /** The page starts writing the note's text: it has [text], which goes on from [stored], the note's as saved. */
    data class WritingStarted(val stored: String, val text: String) : NoteAction
    /** The page went out of sight (the app in the background, the screen off): what is written is saved at once. */
    data object SaveNow : NoteAction
    /** Editing ended: the #tags written become the note's tags (they stay in the text), an &project its project. */
    data object FinishedEditing : NoteAction
    /** The cursor is at [cursor] while writing: kept, to go on from there next time. */
    data class CursorMoved(val cursor: NoteCursor) : NoteAction
    /** The note is locked or opened for writing: kept, for the next time it opens. */
    data class ModeChanged(val mode: NoteMode) : NoteAction
    data class Archive(val archived: Boolean) : NoteAction
    /** The note goes to another space, out of its project; the tasks linked to it go too. */
    data class SpacePicked(val space: SpaceId) : NoteAction
    /** The note is in the project, in place of the one it was in; null for none. */
    data class ProjectPicked(val project: ProjectId?) : NoteAction
    /** The note is in a new project of its space, or in the one it has by that name. */
    data class ProjectNamed(val name: String) : NoteAction
    data class DetachTask(val task: TaskId) : NoteAction
    data class TodoToggled(val line: Int) : NoteAction
    data object Delete : NoteAction
    data object ExtractTasks : NoteAction
    data object ExtractWithRules : NoteAction
    data class ProposalEdited(val index: Int, val proposal: Proposed) : NoteAction
    data object CandidatesDismissed : NoteAction
    data class CreateTasks(val picked: List<Int>) : NoteAction
}

/** How long writing stops before what is written is saved. */
const val SAVE_PAUSE_MS = 300L

/**
 * One note's page. The text being edited stays in the screen (with its cursor); what is written is kept here as a
 * draft and saved after a pause, or at once before another action on the note, when the page goes out of sight and
 * when it closes, so no more than a pause of writing can be lost. Deleting or archiving leaves the page, so they run
 * in the app's scope and their Undo outlives the page. What reads the whole text (the title it gives, its tags) runs on [compute].
 */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class NoteViewModel(
    private val id: NoteId,
    private val notes: NoteRepository,
    private val tasks: TaskRepository,
    private val spaces: SpaceRepository,
    private val projects: ProjectRepository,
    private val settings: SettingsRepository,
    private val trash: TrashRepository,
    private val messages: Messages,
    private val appScope: CoroutineScope,
    private val extractNoteTasks: ExtractNoteTasks,
    private val compute: CoroutineDispatcher,
    /** The pictures of the notes; none where a test doesn't need them. */
    private val attachments: AttachmentRepository? = null,
    /** The pictures of the notes on Pallino Cloud, for those of a note that came and aren't here yet; none in tests. */
    private val blobs: BlobRepository? = null,
    /** Reads the text of a photo; none where a test doesn't need it. */
    private val readPhotoText: ReadPhotoText? = null,
    /** Where the cursor was left in each note; none where a test doesn't need it. */
    private val cursors: NoteCursorRepository? = null,
    /** How each note is shown; none where a test doesn't need it. */
    private val modes: NoteModeRepository? = null,
    /** The app's clock: "friday" in a line made a task is from today. */
    private val clock: Clock = Clock.systemDefaultZone(),
    /** Made just now to be written: left with nothing in it, it was never there. */
    private val isNew: Boolean = false,
) : ViewModel() {
    private data class Review(
        val source: Note? = null, val proposals: List<Proposed>? = null,
        val busy: Boolean = false, val problem: AiExtraction? = null, val inCloud: Boolean = false,
    )
    private val review = MutableStateFlow(Review())
    private var extractionJob: Job? = null

    /** The text as last written, while it isn't saved (the name follows it, when it is taken from it). */
    private val draft = MutableStateFlow<String?>(null)
    private val saving = Mutex()

    /**
     * The [text] being written and the saved one it goes on from, [base]; the changes made elsewhere that are in it and
     * not yet in the page's ([joined]), and how many there were in all ([nth]). In one, as it is written on the main
     * thread and saved on others.
     */
    private data class Writing(val base: String, val text: String, val joined: List<JoinedText> = emptyList(), val nth: Int = 0) {
        fun changedElsewhere(base: String, to: String) = Writing(base, to, joined + JoinedText(nth + 1, text, to), nth + 1)
    }
    private val writing = MutableStateFlow<Writing?>(null)

    /** Where Edit puts the cursor: where it was left last time, read once, then where writing stopped. */
    private val cursor = MutableStateFlow<NoteCursor?>(null)
    /** Where it is as it moves: not in the state, which isn't worked out again at every key. */
    private var lastCursor: NoteCursor? = null
    /** Where it moved to and isn't kept yet. */
    private val cursorMoved = MutableStateFlow<NoteCursor?>(null)

    /** The mode chosen for the note ([Chosen.mode] null: none, written in); null until it is read. */
    private class Chosen(val mode: NoteMode?)
    private val chosen = MutableStateFlow(if (modes == null) Chosen(null) else null)

    init {
        // one save after a pause in writing, however many keys
        viewModelScope.launch { draft.filterNotNull().debounce(SAVE_PAUSE_MS).collect { saveDraft() } }
        viewModelScope.launch { cursors?.read(id)?.let { kept -> if (cursor.value == null && lastCursor == null) cursor.value = kept } }
        viewModelScope.launch { modes?.read(id).let { kept -> if (chosen.value == null) chosen.value = Chosen(kept) } }
        // the cursor too, after a pause
        viewModelScope.launch { cursorMoved.filterNotNull().debounce(SAVE_PAUSE_MS).collect { keepCursor(it) } }
    }

    private suspend fun keepCursor(at: NoteCursor) {
        cursors?.write(id, at)
        cursorMoved.compareAndSet(at, null)
    }

    /** The note, read once for the page and for what its text gives. */
    private val theNote = notes.observeNote(id)
        .onEach { n -> if (n != null && writing.value.let { it != null && it.base != n.body }) viewModelScope.launch { joinElsewhere() } }
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    /**
     * What a long note's text gives ([FromText]), worked out apart, after the note is shown: reading the whole text
     * takes a while. A short one's is worked out with the note.
     */
    private val longText: Flow<FromText?> = theNote
        .map { it?.takeIf { n -> n.body.length > READ_APART_CHARS } }
        .distinctUntilChanged()
        .combine(projects.observeProjects(), ::Pair)
        .mapLatest { (n, all) -> n?.let { fromText(it, all) } }
        .flowOn(compute)
        .onStart { emit(null) }

    /** What the page shows besides the note: Extract tasks' review, its pictures, where writing goes on, whether it is locked. */
    private data class Around(
        val review: Review, val longText: FromText?, val pictures: Map<String, Picture>, val cursor: NoteCursor?, val chosen: Chosen?,
        val joined: List<JoinedText>,
    )

    /**
     * The sizes of the note's pictures, read again only when the pictures it shows change; with Pallino Cloud, whether
     * each is here, again when one arrives, and those that aren't asked from the account.
     */
    private val pictures: Flow<Map<String, Picture>> = theNote
        .map { n -> n?.let { it.space to imageFiles(it.body) } }
        .distinctUntilChanged()
        .flatMapLatest { shown ->
            val (space, files) = shown ?: return@flatMapLatest flowOf(emptyMap())
            when {
                files.isEmpty() -> flowOf(emptyMap())
                blobs != null -> blobs.observePictures(files).onEach { all ->
                    val away = all.values.filter { !it.here }.map { it.file }
                    if (away.isNotEmpty()) blobs.request(space, away)
                }
                else -> flow { emit(attachments?.sizes(files).orEmpty()) }
            }
        }
        .onStart { emit(emptyMap()) }

    private val around = combine(
        review, longText, pictures, cursor, combine(chosen, writing.map { it?.joined.orEmpty() }.distinctUntilChanged(), ::Pair),
    ) { r, long, shown, at, (mode, joined) -> Around(r, long, shown, at, mode, joined) }

    private val linkedTasks = tasks.observeTasks().map { all ->
        all.filter { it.noteId == id }.sortedBy { it.done }
    }.distinctUntilChanged()

    val uiState: StateFlow<NoteUiState> = combine(
        theNote, spaces.observeSpaces(), projects.observeProjects(), around, linkedTasks,
    ) { note, spaceList, projectList, a, linked ->
        val proposed = a.review
        if (note == null) NoteUiState(isLoading = false) else NoteUiState(
            isLoading = false, note = note, space = spaceList.firstOrNull { it.id == note.space },
            spaces = spaceList, projects = projectList.filter { it.space == note.space }, project = projectOfNote(note.space, note.projectId, note.tags, projectList),
            linkedTasks = linked, candidates = proposed.proposals,
            extracting = proposed.busy, extractingInCloud = proposed.busy && proposed.inCloud, extractionProblem = proposed.problem,
            extractionStale = proposed.source != null && proposed.source != note, pictures = a.pictures,
            // never locked, a note opens written in
            cursor = a.cursor, mode = a.chosen?.let { it.mode ?: NoteMode(locked = false) }, joined = a.joined,
            shown = (a.longText?.takeIf { it.note == note } ?: if (note.body.length <= READ_APART_CHARS) fromText(note, projectList) else null)?.shown ?: note,
        )
    }.flowOn(compute).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NoteUiState())

    private val note get() = uiState.value.note

    /** [note] as it is [shown]: with the tags older versions kept apart written in it. */
    private class FromText(val note: Note, val shown: Note)

    private fun fromText(note: Note, projects: List<Project>): FromText {
        val here = projects.filter { it.space == note.space }
        return FromText(note, withTagsWritten(note) { callsUp(it, here) })
    }

    /**
     * Saves the draft, if there is one, on [compute]: a name taken from the text follows it (the repository keeps it in
     * step), the #tags written (one taken out of the text leaves the note). True if it saved.
     */
    private suspend fun saveDraft(): Boolean = saving.withLock {
        val d = draft.value ?: return@withLock false
        val w = writing.value ?: return@withLock false
        val n = note ?: return@withLock false
        val here = projects.getProjects().filter { it.space == n.space }
        val edited = withContext(compute) { n.copy(body = w.text, tags = writtenTags(n.tags, n.title, w.text) { callsUp(it, here) }) }
        val saved = notes.update(edited, from = n.copy(body = w.base))
        // written again meanwhile, it waits for its own pause
        draft.compareAndSet(d, null)
        // changed elsewhere in the meantime, it was saved joined with that: the page goes on from there
        if (saved != null) join(w.text, saved.body)
        true
    }

    /** The note's text isn't the one the page's goes on from: changed elsewhere (the sync, another page), it is taken in. */
    private suspend fun joinElsewhere() = saving.withLock {
        val base = writing.value?.base ?: return@withLock
        // the note as it is now: what came may be one of this page's own saves, or older than the last
        val now = notes.getNote(id)?.body ?: return@withLock
        if (now != base) join(base, now)
    }

    /** The page's text, which goes on from [from], takes in what made it [now], the note's as saved. */
    private suspend fun join(from: String, now: String) {
        while (true) {
            val w = writing.value ?: return
            // the room around a text goes as it is saved, and stays while it is written
            val text = if (from.trim() == now.trim()) w.text else withContext(compute) { mergeText(from, w.text, now) }
            val next = if (text == w.text) w.copy(base = now) else w.changedElsewhere(now, text)
            // a key typed as the two were being joined: again, with it
            if (writing.compareAndSet(w, next)) return
        }
    }

    /** The note as saved, with the draft in it: what an action on the note starts from. */
    private suspend fun settled(): Note? =
        if (saveDraft()) notes.getNote(id) else note

    /** Saves the draft in the app's scope, so that it is saved even if the page closes, then does [then]. */
    private fun afterSaving(scope: CoroutineScope = appScope, then: suspend (Note) -> Unit) {
        scope.launch { settled()?.let { then(it) } }
    }

    fun onAction(action: NoteAction) {
        if (note == null) return
        when (action) {
            is NoteAction.WritingStarted -> writing.update { w ->
                val unsaved = w?.takeIf { draft.value != null }
                val starting = Writing(unsaved?.base ?: action.stored, action.text, nth = w?.nth ?: 0)
                // locked and opened again before the last keys were saved: the page takes them in
                if (unsaved == null || unsaved.text == action.text) starting else starting.changedElsewhere(starting.base, unsaved.text)
            }
            is NoteAction.Edited -> draft.value = writing.updateAndGet { w ->
                // a key typed before the page took in the last changes made elsewhere: they are there all the same
                val late = w?.joined.orEmpty().filter { it.nth > action.joined }
                Writing(w?.base ?: note?.body.orEmpty(), late.takenIn(action.body), late, w?.nth ?: 0)
            }?.text
            NoteAction.SaveNow -> appScope.launch { saveDraft() }
            NoteAction.FinishedEditing -> {
                lastCursor?.let { cursor.value = it }
                cursorMoved.value?.let { at -> appScope.launch { keepCursor(at) } }
                afterSaving { notes.commit(id) }
            }
            is NoteAction.ModeChanged -> {
                chosen.value = Chosen(action.mode)
                appScope.launch { modes?.write(id, action.mode) }
            }
            is NoteAction.CursorMoved -> {
                lastCursor = action.cursor
                cursorMoved.value = action.cursor
            }
            is NoteAction.Archive -> afterSaving { n ->
                val what = what(n)
                notes.archive(id, action.archived)
                if (action.archived) messages.show("$what archived", "Undo") { notes.archive(id, false) }
                else messages.show("$what back in Notes")
            }
            is NoteAction.SpacePicked -> afterSaving { n -> move(n, action.space) }
            is NoteAction.ProjectPicked -> afterSaving { n ->
                val here = projectsBeside(n)
                val project = here.firstOrNull { it.id == action.project }
                if (project != null) put(n) { inProject(it, project, here) } else if (action.project == null) put(n) { inNoProject(it, here) }
            }
            is NoteAction.ProjectNamed -> afterSaving { n ->
                when (val made = projects.add(n.space, action.name)) {
                    is AddProjectResult.Added -> projectsBeside(n).let { here -> put(n) { inProject(it, made.project, here) } }
                    else -> messages.show("There is no room for another project in this space")
                }
            }
            is NoteAction.DetachTask -> appScope.launch {
                if (tasks.getTask(action.task)?.noteId != id) return@launch
                tasks.attachToNote(action.task, null)
                messages.show("Taken off the note", "Undo") {
                    val task = tasks.getTask(action.task)
                    if (task != null && task.noteId == null && notes.getNote(id) != null) tasks.attachToNote(action.task, id)
                }
            }
            is NoteAction.TodoToggled -> afterSaving { notes.toggleTodo(id, action.line) }
            NoteAction.Delete -> afterSaving { n ->
                val entry = notes.delete(id)
                val text = if (n.isTemplate) "Template deleted" else "Note deleted"
                if (entry == null) messages.show(text) else messages.show(text, "Undo") { if (trash.restore(entry)) messages.show("Put back") }
            }
            NoteAction.ExtractTasks -> afterSaving(viewModelScope) { n -> extract(n, false) }
            NoteAction.ExtractWithRules -> afterSaving(viewModelScope) { n -> extract(n, true) }
            is NoteAction.ProposalEdited -> {
                val current = review.value
                val proposals = current.proposals ?: return
                val old = proposals.getOrNull(action.index) ?: return
                val edit = action.proposal
                if (edit.task.title.isBlank() || edit.task.id != old.task.id || edit.task.noteId != id || edit.task.space != current.source?.space) return
                if (edit.parent != null && (edit.under != null || edit.parent !in 0 until action.index || proposals[edit.parent].isSubtask)) return
                // the existing task it was found under can be kept or left, not chosen anew; a change stays a change
                if (edit.under != null && edit.under != old.under) return
                if (edit.replaces != old.replaces || edit.replaces != null && edit.isSubtask) return
                // Making a parent into a subtask promotes its former children to top-level tasks.
                review.value = current.copy(proposals = proposals.mapIndexed { i, p ->
                    when { i == action.index -> edit; edit.isSubtask && p.parent == action.index -> p.copy(parent = null); else -> p }
                })
            }
            NoteAction.CandidatesDismissed -> dismissExtraction()
            is NoteAction.CreateTasks -> {
                val current = review.value
                val source = current.source ?: return
                val proposed = current.proposals ?: return
                if (current.busy) return
                viewModelScope.launch {
                    if (notes.getNote(id) != source) {
                        messages.show("Note changed. Extract tasks again before saving.")
                        return@launch
                    }
                    dismissExtraction()
                    val made = tasks.addProposed(proposed, action.picked, source.projectId, source)
                    val changed = proposed.mapNotNull { it.replaces?.id }.toSet()
                    val updated = made.count { it.id in changed }
                    val attached = made.size - updated
                    fun tasks(n: Int) = "$n " + if (n == 1) "task" else "tasks"
                    messages.show(when {
                        made.isEmpty() -> "No tasks saved. The note or its tasks changed, or these tasks are already linked; extract again."
                        updated == 0 -> "${tasks(attached)} attached to this note"
                        attached == 0 -> "${tasks(updated)} updated"
                        else -> "${tasks(attached)} attached to this note, $updated updated"
                    })
                }
            }
        }
    }

    private suspend fun projectsBeside(n: Note) = projects.getProjects().filter { it.space == n.space }

    private suspend fun put(n: Note, change: (NotePlaces) -> NotePlaces) {
        val places = change(NotePlaces(n.projectId, n.tags, n.body))
        notes.update(n.copy(projectId = places.project, tags = places.tags, body = places.body), from = n)
    }

    /** Moves [n] to [space]; Undo puts it back in its project, with its tasks as they were. */
    private suspend fun move(n: Note, space: SpaceId) {
        val moved = notes.moveToSpace(id, space) ?: return
        val name = spaces.getSpaces().firstOrNull { it.id == space }?.name.orEmpty()
        // as many as its page counts, without their subtasks
        val with = when (val linked = moved.count { it.noteId == id }) { 0 -> ""; 1 -> " with its task"; else -> " with its $linked tasks" }
        messages.show("Moved to $name$with", "Undo") {
            val now = notes.getNote(id)?.takeIf { it.space == space } ?: return@show
            notes.update(now.copy(space = n.space, projectId = n.projectId, tags = (n.tags + now.tags).distinct()), from = now)
            if (moved.isNotEmpty()) tasks.restore(moved)
        }
    }

    private fun extract(source: Note, rules: Boolean) {
        extractionJob?.cancel()
        review.value = Review(source = source, busy = true)
        extractionJob = viewModelScope.launch {
            if (extractNoteTasks.engineFor(rules) is AiEngine.Cloud) review.value = review.value.copy(inCloud = true)
            val result = extractNoteTasks(source, rules)
            ensureActive()
            review.value = when (result) {
                is NoteExtraction.Ready -> Review(source, result.proposals)
                is NoteExtraction.Problem -> Review(source, problem = result.reason)
            }
        }
    }

    /** Closing, the page leaves no draft behind: it is saved in the app's scope, which outlives it. */
    override fun onCleared() {
        if (draft.value != null || isNew) appScope.launch {
            saveDraft()
            if (isNew) dropIfEmpty()
        }
        cursorMoved.value?.let { at -> appScope.launch { keepCursor(at) } }
    }

    /** Gone for good, not to the trash, when it has no text, no name of its own and no task. */
    private suspend fun dropIfEmpty() {
        val n = notes.getNote(id) ?: return
        if (n.body.isNotBlank() || n.isTemplate || n.title != autoTitle("") || tasks.getTasks().any { it.noteId == id }) return
        notes.delete(id)?.let { trash.forget(it) }
    }

    fun dismissExtraction() {
        extractionJob?.cancel()
        extractionJob = null
        review.value = Review()
    }

    /**
     * Keeps the picture at [uri] (one the user picked) and gives the line that shows it, to write in the text where the
     * cursor is; null when it can't be read. The text, with the line in it, is saved as anything written.
     */
    suspend fun addPicture(uri: String): String? = attachments?.addImage(uri)?.let { imageLine(it.file) }

    /**
     * The text of the photo at [uri] (one the user picked), to write in the note where the cursor is; null when none
     * came, and the user is told why. The photo itself isn't kept.
     */
    suspend fun readPhoto(uri: String): String? {
        val reading = readPhotoText?.invoke(uri) ?: PhotoReading.Unavailable
        photoReadingMessage(reading)?.let { messages.show(it) }
        return (reading as? PhotoReading.Read)?.text
    }

    /** The selected lines stay in the note, including any independent checklist marks. */
    suspend fun makeTasks(text: String, fromLine: Int, toLine: Int) {
        val lines = withContext(compute) { taskLinesIn(text, fromLine, toLine) }
        if (lines.isEmpty()) messages.show("Write something to do on the line first")
        else linkTasks(lines)
    }

    suspend fun addLinkedTask(title: String): Boolean =
        title.isNotBlank() && linkTasks(listOf(TaskLine(title.trim())))

    private suspend fun linkTasks(lines: List<TaskLine>): Boolean {
        saveDraft()
        val n = notes.getNote(id)?.takeUnless { it.isTemplate } ?: return false
        val parts = settings.getSettings().dayParts
        val now = LocalDateTime.now(clock)
        val proposals = withContext(compute) {
            lines.mapNotNull { line ->
                val words = if (line.source.isEmpty()) line.words else plainText(line.words)
                val parsed = TaskParse(words, now = now, dayParts = parts).toTask(n.space)
                if (parsed.title.isBlank()) return@mapNotNull null
                Proposed(parsed.copy(noteId = id, done = line.done, source = line.source, tags = capTags(parsed.tags + n.tags)))
            }
        }
        if (proposals.isEmpty()) {
            messages.show("Give the task a name first")
            return false
        }
        val made = tasks.addProposed(proposals, proposals.indices.toList(), n.projectId, n)
        if (made.isNotEmpty() && lines.singleOrNull()?.source == "") return true
        messages.show(when (made.size) {
            0 -> if (notes.getNote(id) != n) "The note changed. Try again" else "Already linked to this note"
            1 -> "Task made: “${made.single().title}”"
            else -> "${made.size} tasks made"
        })
        return made.isNotEmpty()
    }

    private fun what(n: Note) = if (n.isTemplate) "Template" else "Note"

    companion object {
        /** [compute]: where the text is read (the title it gives, its tags). */
        fun factory(container: AppContainer, id: NoteId, compute: CoroutineDispatcher = Dispatchers.Default, isNew: Boolean = false) = viewModelFactory {
            initializer {
                NoteViewModel(
                    id, container.notes, container.tasks, container.spaces, container.projects, container.settings,
                    container.trash,
                    container.messages, container.appScope, container.extractNoteTasks, compute, container.attachments, container.blobs,
                    container.readPhotoText, container.noteCursors, container.noteModes, container.clock, isNew,
                )
            }
        }
    }
}
