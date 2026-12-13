package com.gabriele.pallino.ui.notes

import com.gabriele.pallino.logic.notes.listAsNote
import com.gabriele.pallino.data.settings.SettingsRepository
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.gabriele.pallino.AppContainer
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.NoteType
import com.gabriele.pallino.data.Project
import com.gabriele.pallino.data.ProjectId
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.notes.NoteRepository
import com.gabriele.pallino.data.notes.NoteCursor
import com.gabriele.pallino.data.notes.NoteCursorRepository
import com.gabriele.pallino.data.notes.NoteMode
import com.gabriele.pallino.data.notes.NoteModeRepository
import com.gabriele.pallino.data.places.PlaceRepository
import com.gabriele.pallino.data.projects.ProjectRepository
import com.gabriele.pallino.data.spaces.SpaceRepository
import com.gabriele.pallino.data.tasks.TaskRepository
import com.gabriele.pallino.data.trash.TrashRepository
import com.gabriele.pallino.data.tasks.Proposed
import com.gabriele.pallino.data.ai.AiEngine
import com.gabriele.pallino.data.ai.AiExtraction
import com.gabriele.pallino.logic.tagsIn
import com.gabriele.pallino.logic.notes.ExtractNoteTasks
import com.gabriele.pallino.logic.notes.ReadPhotoText
import com.gabriele.pallino.data.ai.PhotoReading
import com.gabriele.pallino.logic.notes.NoteExtraction
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import com.gabriele.pallino.logic.autoTitle
import com.gabriele.pallino.logic.clearDone
import com.gabriele.pallino.logic.notePallino
import com.gabriele.pallino.logic.similarNotes
import com.gabriele.pallino.logic.withTagsWritten
import com.gabriele.pallino.logic.writtenTags
import com.gabriele.pallino.ui.common.Messages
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
import com.gabriele.pallino.data.blobs.BlobRepository
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.gabriele.pallino.logic.notes.writtenText
import com.gabriele.pallino.logic.notes.writtenTitle
import com.gabriele.pallino.logic.notes.imageLine
import com.gabriele.pallino.logic.notes.imageFiles
import com.gabriele.pallino.data.attachments.Picture
import com.gabriele.pallino.data.attachments.AttachmentRepository
import com.gabriele.pallino.logic.NoteFormat
import com.gabriele.pallino.logic.notesZip
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.TaskId
import com.gabriele.pallino.logic.TaskParse
import com.gabriele.pallino.logic.plainText
import com.gabriele.pallino.logic.notes.taskLinesIn
import com.gabriele.pallino.logic.notes.withTaskLines
import com.gabriele.pallino.data.capTags
import java.time.Clock
import java.time.LocalDateTime

data class NoteUiState(
    val isLoading: Boolean = true,
    /** null once loaded: the note isn't there (deleted, merged away). */
    val note: Note? = null,
    val space: Space? = null,
    /** Every space, to tell apart templates with the same name. */
    val spaces: List<Space> = emptyList(),
    /** The projects of the note's space. */
    val projects: List<Project> = emptyList(),
    /** Every space's projects: where a task in the note can go, from its editor. */
    val allProjects: List<Project> = emptyList(),
    /** How many tasks are attached to the note. */
    val linkedTasks: Int = 0,
    /**
     * Notes of its space that look like it, with how much: worked out off the main thread when the page opens and when
     * the menu with Merge does, they come after the note.
     */
    val similar: List<Pair<Note, Double>> = emptyList(),
    /** The templates "@" can insert while writing (every space's but this one). */
    val templates: List<Note> = emptyList(),
    /** The tags of the space's tasks and notes, the most used first: what Tags offers while writing. */
    val tags: List<String> = emptyList(),
    /** The tasks "Extract tasks" proposes, while its sheet is open. */
    val candidates: List<Proposed>? = null,
    val extracting: Boolean = false,
    /** The note being extracted has gone to the cloud (Google AI Studio), not the phone's model or the rules. */
    val extractingInCloud: Boolean = false,
    val extractionProblem: AiExtraction? = null,
    val extractionStale: Boolean = false,
    /** The known places, for the location of a proposed task. */
    val placeNames: List<String> = emptyList(),
    /** The name the saved text gives: shown in an emptied name field, as the name the note will take. */
    val titleFromText: String = "",
    /**
     * The note as it is shown and edited: with the tags older versions kept apart written in it ([withTagsWritten]);
     * [shownTitle] is what Rename's field, or a list's title over its items, holds (empty when the name is taken from the
     * text). Read off the main thread.
     */
    val shown: Note? = null,
    val shownTitle: String = "",
    /** The sizes of the pictures the note shows, by file name: the preview keeps their room before reading them. */
    val pictures: Map<String, Picture> = emptyMap(),
    /** Where the cursor was left in the note, on this phone: writing goes on from there. */
    val cursor: NoteCursor? = null,
    /** How the page shows the note, chosen on this phone or its kind's; null until it is read. */
    val mode: NoteMode? = null,
)

sealed interface NoteAction {
    /**
     * The text was changed in the editor; a name taken from the text follows it. A list has its [title] over its items
     * too, as its field holds it: left empty, it is taken from the items. Kept as a draft and saved after a pause in
     * writing ([SAVE_PAUSE_MS]), or at once before anything else is done with the note.
     */
    data class Edited(val body: String, val title: String? = null) : NoteAction
    /**
     * The note's name, from its menu: what it is called where it is named (its file, Search, a task's note), never
     * shown over its text. Left empty, it is taken from the text again and follows it.
     */
    data class Renamed(val name: String) : NoteAction
    /** The page went out of sight (the app in the background, the screen off): what is written is saved at once. */
    data object SaveNow : NoteAction
    /** The menu with Merge opens: the similar notes are looked for again, as the notes may have changed. */
    data object LookForSimilar : NoteAction
    /** Editing ended: the #tags written become the note's tags (they stay in the text), an &project its project. */
    data object FinishedEditing : NoteAction
    /** The cursor is at [cursor] while writing: kept, to go on from there next time. */
    data class CursorMoved(val cursor: NoteCursor) : NoteAction
    /** The note is locked or opened for writing, or written in another way: kept, for the next time it opens. */
    data class ModeChanged(val mode: NoteMode) : NoteAction
    data object TogglePin : NoteAction
    data class Archive(val archived: Boolean) : NoteAction
    data class ProjectPicked(val project: ProjectId?) : NoteAction
    data class TodoToggled(val line: Int) : NoteAction
    /** Takes the ticked items out of a list, with Undo. */
    data object ClearDone : NoteAction
    data object Delete : NoteAction
    data object ExtractTasks : NoteAction
    data object ExtractWithRules : NoteAction
    data class ProposalEdited(val index: Int, val proposal: Proposed) : NoteAction
    data object CandidatesDismissed : NoteAction
    data class CreateTasks(val picked: List<Int>) : NoteAction
    /** A task in the note was changed in its editor, opened on the note. */
    data class TaskEdited(val task: Task) : NoteAction
    /** A task there was already was put in the note: one that belonged to no note belongs to this one now. */
    data class TaskAttached(val task: TaskId) : NoteAction
}

/**
 * How a note opens when no mode was chosen for it: a text written in, rendered as it is typed; a list and a bookmark
 * read, as their previews are what they are opened for (ticking items, the page a link goes to).
 */
fun modeOf(note: Note): NoteMode = NoteMode(locked = note.type == NoteType.List || note.type == NoteType.Bookmark)

/** How long writing stops before what is written is saved. */
const val SAVE_PAUSE_MS = 300L

/**
 * One note's page. The text being edited stays in the screen (with its cursor); what is written is kept here as a
 * draft and saved after a pause, or at once before another action on the note, when the page goes out of sight and
 * when it closes, so no more than a pause of writing can be lost. Deleting or archiving leaves the page, so they run
 * in the app's scope and their Undo outlives the page. What reads the whole text (the title it gives, its tags, the
 * similar notes) runs on [compute].
 */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class NoteViewModel(
    private val id: NoteId,
    private val notes: NoteRepository,
    private val tasks: TaskRepository,
    spaces: SpaceRepository,
    private val projects: ProjectRepository,
    places: PlaceRepository,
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
) : ViewModel() {
    private data class Review(
        val source: Note? = null, val proposals: List<Proposed>? = null,
        val busy: Boolean = false, val problem: AiExtraction? = null, val inCloud: Boolean = false,
    )
    private val review = MutableStateFlow(Review())
    private var extractionJob: Job? = null
    private val placeNames = MutableStateFlow<List<String>>(emptyList())

    /**
     * What is written and not saved yet: the text (the name follows it, when it is taken from it), and a list's title
     * field as it is (empty: taken from the items; null: not a list).
     */
    private data class Draft(val body: String, val title: String?)
    private val draft = MutableStateFlow<Draft?>(null)
    private val saving = Mutex()

    /** Where Edit puts the cursor: where it was left last time, read once, then where writing stopped. */
    private val cursor = MutableStateFlow<NoteCursor?>(null)
    /** Where it is as it moves: not in the state, which isn't worked out again at every key. */
    private var lastCursor: NoteCursor? = null
    /** Where it moved to and isn't kept yet. */
    private val cursorMoved = MutableStateFlow<NoteCursor?>(null)

    /** The mode chosen for the note ([Chosen.mode] null: none, its kind's); null until it is read. */
    private class Chosen(val mode: NoteMode?)
    private val chosen = MutableStateFlow(if (modes == null) Chosen(null) else null)

    init {
        viewModelScope.launch { places.observePlaces().collect { list -> placeNames.value = list.map { it.name } } }
        // one save after a pause in writing, however many keys
        viewModelScope.launch { draft.filterNotNull().debounce(SAVE_PAUSE_MS).collect { saveDraft() } }
        viewModelScope.launch { cursors?.read(id)?.let { kept -> if (cursor.value == null && lastCursor == null) cursor.value = kept } }
        viewModelScope.launch { modes?.read(id).let { kept -> if (chosen.value == null) chosen.value = Chosen(kept) } }
        // a list opened becomes a note, once
        viewModelScope.launch {
            val n = notes.getNote(id) ?: return@launch
            if (n.type == NoteType.List) notes.update(listAsNote(n))
        }
        // the cursor too, after a pause
        viewModelScope.launch { cursorMoved.filterNotNull().debounce(SAVE_PAUSE_MS).collect { keepCursor(it) } }
    }

    private suspend fun keepCursor(at: NoteCursor) {
        cursors?.write(id, at)
        cursorMoved.compareAndSet(at, null)
    }

    /** Asks for the similar notes: 0 not yet; then once the note is shown, and each time the menu with Merge opens. */
    private val lookForSimilar = MutableStateFlow(0)

    /**
     * The notes of its space like this one. Comparing reads their texts, so it is done only when asked
     * ([lookForSimilar]), not at every change of a note.
     */
    private val similar: Flow<List<Pair<Note, Double>>> = lookForSimilar
        .mapLatest { asked ->
            if (asked == 0) return@mapLatest emptyList()
            val n = notes.getNote(id) ?: return@mapLatest emptyList()
            val others = notes.getNotes().filter { it.space == n.space && it.id != id }
            withContext(compute) { similarNotes(n, others, limit = 50) }
        }

    /**
     * The note, read once for the page and for what its text gives. A list (type List, made when Notes had lists of
     * their own) is shown as a note ([listAsNote]), and saved as one as soon as it is opened.
     */
    private val theNote = notes.observeNote(id).map { it?.let(::listAsNote) }
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    /**
     * What a long note's text gives ([FromText]), worked out apart, after the note is shown: reading the whole text
     * takes a while. A short one's is worked out with the note.
     */
    private val longText: Flow<FromText?> = theNote
        .map { it?.takeIf { n -> n.body.length > READ_APART_CHARS } }
        .distinctUntilChanged()
        .mapLatest { it?.let(::fromText) }
        .flowOn(compute)
        .onStart { emit(null) }

    /** What the page shows besides the note: Extract tasks' review, the places, the similar notes, the templates. */
    private data class Around(
        val review: Review, val places: List<String>, val similar: List<Pair<Note, Double>>, val templates: List<Note>,
        val longText: FromText?, val pictures: Map<String, Picture> = emptyMap(), val cursor: NoteCursor? = null,
        val tags: List<String> = emptyList(), val chosen: Chosen? = null,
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

    /** The tags of the note's space, for Tags while writing, as Add has them. */
    private val spaceTags: Flow<List<String>> = combine(
        theNote.map { it?.space }.distinctUntilChanged(), tasks.observeTasks(), notes.observeNotes(),
    ) { space, taskItems, noteItems -> space?.let { tagsIn(it, taskItems, noteItems) }.orEmpty() }
        .distinctUntilChanged()
        .onStart { emit(emptyList()) }

    private val around = combine(
        combine(review, placeNames, similar, notes.observeTemplates().map { all -> all.filter { it.id != id } }, longText, ::Around),
        pictures,
        cursor,
        spaceTags,
        chosen,
    ) { a, p, c, t, m -> a.copy(pictures = p, cursor = c, tags = t, chosen = m) }

    val uiState: StateFlow<NoteUiState> = combine(
        theNote, tasks.observeTasks(), spaces.observeSpaces(), projects.observeProjects(), around,
    ) { note, taskItems, spaceList, projectList, a ->
        val (proposed, knownPlaces, alike, templates, long) = a
        if (note == null) NoteUiState(isLoading = false) else NoteUiState(
            isLoading = false, note = note, space = spaceList.firstOrNull { it.id == note.space }, spaces = spaceList,
            projects = projectList.filter { it.space == note.space }, allProjects = projectList, linkedTasks = taskItems.count { it.noteId == id },
            similar = alike, templates = templates, tags = a.tags, candidates = proposed.proposals,
            extracting = proposed.busy, extractingInCloud = proposed.busy && proposed.inCloud, extractionProblem = proposed.problem,
            extractionStale = proposed.source != null && proposed.source != note, placeNames = knownPlaces, pictures = a.pictures,
            cursor = a.cursor, mode = a.chosen?.let { it.mode ?: modeOf(note) },
        ).withText(note, long?.takeIf { it.note == note } ?: if (note.body.length <= READ_APART_CHARS) fromText(note) else null)
    }.flowOn(compute).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NoteUiState())

    init {
        // the similar notes once the note is in sight: reading every text, they would keep it waiting. After uiState:
        // on the main thread this starts at once.
        viewModelScope.launch {
            uiState.first { it.note != null }
            lookForSimilar.value++
        }
    }

    private val note get() = uiState.value.note

    /**
     * What [note]'s text gives the page: the name it takes from it, the note as shown (with the tags older versions
     * kept apart written in it), what Rename's field holds.
     */
    private class FromText(val note: Note, val fromText: String, val shown: Note, val shownTitle: String)

    private fun fromText(note: Note): FromText {
        val fromText = autoTitle(note.type, note.body)
        val shown = withTagsWritten(note)
        // the tags older versions kept apart go at the end: the name the text gives is the same
        val shownFromText = if (shown.body == note.body) fromText else autoTitle(shown.type, shown.body)
        return FromText(note, fromText, shown, if (shown.title == shownFromText) "" else shown.title)
    }

    /** With what [note]'s text gives, once it has been worked out ([text]); until then the note as it is. */
    private fun NoteUiState.withText(note: Note, text: FromText?): NoteUiState = if (text == null) copy(shown = note, shownTitle = note.title)
    else copy(titleFromText = text.fromText, shown = text.shown, shownTitle = text.shownTitle)

    /**
     * Saves the draft, if there is one, on [compute]: a name taken from the text follows it (the repository keeps it in
     * step), a list's title left empty is taken from its items, the #tags written (one taken out of the text leaves the
     * note). True if it saved.
     */
    private suspend fun saveDraft(): Boolean = saving.withLock {
        val d = draft.value ?: return@withLock false
        val n = note ?: return@withLock false
        val edited = withContext(compute) {
            val title = d.title ?: n.writtenTitle
            n.copy(
                title = if (d.title == null) n.title else d.title.ifBlank { autoTitle(n.type, d.body) }, body = d.body,
                tags = writtenTags(n.tags, title, writtenText(n.type, d.body)),
            )
        }
        notes.update(edited)
        // written again meanwhile, it waits for its own pause
        draft.compareAndSet(d, null)
        true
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
            is NoteAction.Edited -> draft.value = Draft(action.body, action.title)
            is NoteAction.Renamed -> afterSaving { n ->
                // emptied, the name is the text's again, and follows it from now on
                val name = action.name.trim().ifEmpty { autoTitle(n.type, n.body) }
                if (name != n.title) notes.update(n.copy(title = name, tags = writtenTags(n.tags, name, n.writtenText)))
            }
            NoteAction.SaveNow -> appScope.launch { saveDraft() }
            NoteAction.LookForSimilar -> lookForSimilar.value++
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
            NoteAction.TogglePin -> afterSaving { n -> notes.update(n.copy(pinned = !n.pinned)) }
            is NoteAction.Archive -> afterSaving { n ->
                val what = what(n)
                notes.archive(id, action.archived)
                if (action.archived) messages.show("$what archived", "Undo") { notes.archive(id, false) }
                else messages.show("$what back in Notes")
            }
            is NoteAction.ProjectPicked -> afterSaving { n -> notes.update(n.copy(projectId = action.project)) }
            is NoteAction.TodoToggled -> afterSaving { notes.toggleTodo(id, action.line) }
            is NoteAction.TaskEdited -> appScope.launch { tasks.update(action.task) }
            is NoteAction.TaskAttached -> appScope.launch {
                val t = tasks.getTask(action.task) ?: return@launch
                if (t.noteId == null && note?.isTemplate == false) tasks.update(t.copy(noteId = id))
            }
            NoteAction.ClearDone -> afterSaving { n ->
                // the tags of the items taken away leave with them; those kept apart by older versions are written first
                val shown = withTagsWritten(n)
                val body = clearDone(shown.body)
                notes.update(shown.copy(body = body, tags = writtenTags(shown.tags, shown.title, body)))
                messages.show("Done items cleared", "Undo") {
                    notes.update(n)
                    messages.show("Put back")
                }
            }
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

    private fun extract(source: Note, rules: Boolean) {
        extractionJob?.cancel()
        review.value = Review(source = source, busy = true)
        extractionJob = viewModelScope.launch {
            if (extractNoteTasks.engineFor(rules) == AiEngine.Cloud) review.value = review.value.copy(inCloud = true)
            val result = extractNoteTasks(source, placeNames.value, rules)
            ensureActive()
            review.value = when (result) {
                is NoteExtraction.Ready -> Review(source, result.proposals)
                is NoteExtraction.Problem -> Review(source, problem = result.reason)
            }
        }
    }

    /** Closing, the page leaves no draft behind: it is saved in the app's scope, which outlives it. */
    override fun onCleared() {
        if (draft.value != null) appScope.launch { saveDraft() }
        cursorMoved.value?.let { at -> appScope.launch { keepCursor(at) } }
    }

    fun dismissExtraction() {
        extractionJob?.cancel()
        extractionJob = null
        review.value = Review()
    }

    /** The note as a .pallino file (with its project and the titles of its tasks), made when it is exported. */
    suspend fun pallino(): String? {
        val n = settled() ?: return null
        val project = n.projectId?.let { p -> projects.getProjects().firstOrNull { it.id == p }?.name }
        return notePallino(n, tasks.getTasks(), project)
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

    /** The note in [format] and the pictures it shows, in one zip; null when it shows none (it is saved as one file). */
    suspend fun noteZip(format: NoteFormat): ByteArray? {
        val n = settled() ?: return null
        val files = imageFiles(n.body)
        if (files.isEmpty()) return null
        val pictures = files.mapNotNull { f -> attachments?.bytes(f)?.let { f to it } }.toMap()
        val project = n.projectId?.let { p -> projects.getProjects().firstOrNull { it.id == p }?.name }
        return notesZip(listOf(n), tasks.getTasks(), format, { project }) { pictures[it] }
    }

    /**
     * Tasks made from the lines [fromLine] to [toLine] of [text] (the note as it is being written), each read as Add
     * reads a task ("call Marco friday !1"): in the note's space and project, linked to it, done when its to-do was
     * ticked. Returns [text] with those lines as the tasks' lines ("- [[ts:<id>|Call Marco]]"), to write in the note;
     * null when no line could be a task. A template makes none: its lines are copied into new notes.
     */
    suspend fun makeTasks(text: String, fromLine: Int, toLine: Int): String? {
        val n = note ?: return null
        if (n.isTemplate) return null
        val lines = taskLinesIn(text, fromLine, toLine)
        if (lines.isEmpty()) return null
        val parts = settings.getSettings().dayParts
        val now = LocalDateTime.now(clock)
        val made = lines.associate { l ->
            val parse = TaskParse(plainText(l.words), placeNames.value, now, parts)
            val parsed = parse.toTask(n.space)
            // the note's space, project and tags, after the line's own tags
            val task = parsed.copy(
                id = TaskId.new(), noteId = id, projectId = n.projectId, done = l.done, source = l.words,
                tags = capTags(parsed.tags + n.tags),
            )
            val saved = tasks.add(task)
            l.line to (saved.id to saved.title)
        }
        messages.show(if (made.size == 1) "Task made: “${made.values.first().second}”" else "${made.size} tasks made")
        return withTaskLines(text, lines, made)
    }

    /** A template made from this note, to open; null for a template. */
    suspend fun saveAsTemplate(): Note? = settled()?.takeUnless { it.isTemplate }?.let { notes.saveAsTemplate(id) }

    /**
     * Merges [other] and this note into the one that stays ([keepCurrent]: this one), with Undo (the absorbed note
     * back with its tasks, the kept one as it was). Returns the note that stays.
     */
    suspend fun merge(other: Note, keepCurrent: Boolean): Note? {
        val n = settled() ?: return null
        val keptBefore = if (keepCurrent) n else other
        val result = (if (keepCurrent) notes.merge(n.id, other.id) else notes.merge(other.id, n.id)) ?: return null
        messages.show("Merged into “${result.kept.title}”", "Undo") {
            val trashed = result.trashed
            if (trashed != null && trash.restore(trashed)) {
                notes.update(keptBefore)
                messages.show("Put back")
            }
        }
        return result.kept
    }

    private fun what(n: Note) = when (n.type) {
        NoteType.Template -> "Template"
        NoteType.List -> "List"
        NoteType.Bookmark -> "Bookmark"
        NoteType.Note -> "Note"
    }

    companion object {
        /** [compute]: where the text is read (the title it gives, its tags, the similar notes). */
        fun factory(container: AppContainer, id: NoteId, compute: CoroutineDispatcher = Dispatchers.Default) = viewModelFactory {
            initializer {
                NoteViewModel(
                    id, container.notes, container.tasks, container.spaces, container.projects, container.places, container.settings,
                    container.trash,
                    container.messages, container.appScope, container.extractNoteTasks, compute, container.attachments, container.blobs,
                    container.readPhotoText, container.noteCursors, container.noteModes, container.clock,
                )
            }
        }
    }
}
