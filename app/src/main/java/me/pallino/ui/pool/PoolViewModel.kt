package me.pallino.ui.pool

import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import me.pallino.AppContainer
import me.pallino.data.ME
import me.pallino.data.Note
import me.pallino.data.NoteId
import me.pallino.data.Project
import me.pallino.data.Space
import me.pallino.data.SpaceId
import me.pallino.data.SwipeAction
import me.pallino.data.Task
import me.pallino.data.TaskId
import me.pallino.data.capTags
import me.pallino.data.notes.NoteHeader
import me.pallino.data.notes.NoteRepository
import me.pallino.data.projects.AddProjectResult
import me.pallino.data.projects.ProjectRepository
import me.pallino.data.settings.CapturePreferences
import me.pallino.data.settings.DayParts
import me.pallino.data.settings.SettingsRepository
import me.pallino.data.settings.TasksPreferences
import me.pallino.data.spaces.SpaceRepository
import me.pallino.data.tasks.TaskRepository
import me.pallino.data.time.TodayRepository
import me.pallino.data.trash.TrashRepository
import me.pallino.logic.dayLabel
import me.pallino.logic.firstDay
import me.pallino.logic.mentionOf
import me.pallino.logic.personFor
import me.pallino.logic.pool.Pool
import me.pallino.logic.pool.PoolFinding
import me.pallino.logic.pool.PoolLine
import me.pallino.logic.pool.PoolPlace
import me.pallino.logic.pool.PoolSection
import me.pallino.logic.pool.PoolSuggestion
import me.pallino.logic.pool.PoolTag
import me.pallino.logic.pool.PoolTarget
import me.pallino.logic.pool.PoolTime
import me.pallino.logic.pool.changed
import me.pallino.logic.pool.lineOf
import me.pallino.logic.pool.plainDayWord
import me.pallino.logic.pool.poolSections
import me.pallino.logic.pool.suggestionsFor
import me.pallino.logic.pool.tagKey
import me.pallino.logic.pool.wordsOf
import me.pallino.logic.projectSlug
import me.pallino.logic.tasks.descendantsOf
import me.pallino.ui.common.Messages
import me.pallino.ui.spaces.PEOPLE_FULL
import me.pallino.ui.tasks.TaskCommands
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime

/** The note of a tag in one [space]: the one called like it, or null when there is none yet; [others] more are there. */
data class PoolNote(val space: Space, val note: NoteHeader?, val others: Int = 0)

/** What the line being written is and does, as of [text]: a key later it is another. */
data class PoolReading(
    val text: String,
    /** Where Enter puts it, and the task it makes; null while there is nothing to add. */
    val target: PoolTarget? = null,
    val task: Task? = null,
    /** Only a tag or a space is written: Enter opens it. */
    val opens: PoolPlace? = null,
    val finding: PoolFinding = PoolFinding(),
    val suggestions: List<PoolSuggestion> = emptyList(),
)

/** The task whose sheet is open, as it is now. */
data class PoolTask(val task: Task, val space: Space, val subtasks: List<Task>)

data class PoolUiState(
    val isLoading: Boolean = true,
    val place: PoolPlace = PoolPlace(),
    val spaces: List<Space> = emptyList(),
    /** The tag shown, or null. */
    val tag: PoolTag? = null,
    /** The tags to go to from here, the ones with most to do first. */
    val tags: List<PoolTag> = emptyList(),
    val sections: List<PoolSection> = emptyList(),
    /** The tasks done are listed too, under their header. */
    val showDone: Boolean = false,
    /** On a tag's page: its note in each of its spaces. */
    val notes: List<PoolNote> = emptyList(),
    /** What each task is under, after its "#". */
    val names: Map<TaskId, String> = emptyMap(),
    /** The subtasks done and all of them, for the tasks that have some. */
    val progress: Map<TaskId, Pair<Int, Int>> = emptyMap(),
    /** Nothing was ever written: the page says how to begin. */
    val isNew: Boolean = false,
    /** The line, once something is on it. */
    val reading: PoolReading? = null,
    /** The space picked on the line for what is being written, if any. */
    val picked: SpaceId? = null,
    val opened: PoolTask? = null,
    val swipeLeft: SwipeAction = SwipeAction.Snooze,
    val capture: CapturePreferences = CapturePreferences(),
    val initials: String = "",
    val today: LocalDate = LocalDate.ofEpochDay(0),
    /** The task just written, for the list to go to it. */
    val added: TaskId? = null,
    /** A tag's note just made, to open. */
    val newNote: NoteId? = null,
) {
    /** The space shown, or null. */
    val space: Space? get() = place.space?.let { id -> spaces.firstOrNull { it.id == id } }
}

sealed interface PoolAction {
    data class Written(val value: TextFieldValue) : PoolAction
    /** Enter: what is written is added, or the place it names opened. */
    data object Entered : PoolAction
    /** The line emptied. */
    data object Cleared : PoolAction
    data class Suggested(val suggestion: PoolSuggestion) : PoolAction
    /** Where the line goes, picked; null leaves it to what is written. */
    data class LineSpacePicked(val space: SpaceId?) : PoolAction
    /** Tasks heard by voice, or pasted one to a line: each added as if it had been written. */
    data class Heard(val texts: List<String>) : PoolAction

    data class Went(val place: PoolPlace) : PoolAction
    data object DoneShown : PoolAction
    data class Toggled(val id: TaskId) : PoolAction
    /** A task and what is under it, done together. */
    data class TreeCompleted(val id: TaskId) : PoolAction
    data class Swiped(val id: TaskId, val action: SwipeAction) : PoolAction
    data class DatePicked(val id: TaskId, val date: LocalDate, val isDay: Boolean) : PoolAction
    /** The list has gone to the task just written ([PoolUiState.added]). */
    data object AddedShown : PoolAction

    data class NoteWanted(val space: SpaceId) : PoolAction
    /** The note just made is open ([PoolUiState.newNote]). */
    data object NoteOpened : PoolAction

    data class Opened(val id: TaskId) : PoolAction
    data class Edited(val value: TextFieldValue) : PoolAction
    /** What was edited is kept. */
    data object EditEntered : PoolAction
    data class DaySet(val day: LocalDate?) : PoolAction
    data class PersonSet(val name: String) : PoolAction
    data class SpaceSet(val space: SpaceId) : PoolAction
    data object Closed : PoolAction
    data object Deleted : PoolAction
}

/**
 * The pool: every task in one list by time, and one line that writes, finds and opens. It is made of what the other pages
 * have (tasks, projects, notes, spaces) through the same repositories; what "#" means and where a line goes is [Pool]'s.
 */
class PoolViewModel(
    private val tasks: TaskRepository,
    private val notes: NoteRepository,
    spaces: SpaceRepository,
    private val projects: ProjectRepository,
    settings: SettingsRepository,
    today: TodayRepository,
    private val trash: TrashRepository,
    private val messages: Messages,
    private val commands: TaskCommands,
    /** The app's: a deletion ends even if the page is left. */
    private val appScope: CoroutineScope,
    private val saved: SavedStateHandle,
    private val clock: Clock = Clock.systemDefaultZone(),
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    val draft = PoolDraft()

    private data class Data(val pool: Pool, val capture: CapturePreferences, val prefs: TasksPreferences, val today: LocalDate)

    /** The one place where a task's sheet starts from: the line it was opened as, read at one moment. */
    private data class Opened(val id: TaskId, val before: PoolLine, val at: LocalDateTime, val dayParts: DayParts)

    private data class Page(val showDone: Boolean = false, val picked: SpaceId? = null, val opened: Opened? = null, val added: TaskId? = null, val newNote: NoteId? = null)

    private val page = MutableStateFlow(Page())

    /** Where one is: outlives the process, as the list is found again as it was left. */
    private val place = combine(saved.getStateFlow<String?>(SPACE, null), saved.getStateFlow<String?>(TAG, null)) { s, t -> PoolPlace(s?.let(::SpaceId), t) }

    private val preferences = combine(settings.observeCapturePreferences(), settings.observeTasksPreferences(), today.observeToday(), ::Triple)
    private val data: StateFlow<Data?> =
        combine(tasks.observeTasks(), spaces.observeSpaces(), projects.observeProjects(), notes.observeNoteHeaders(), preferences) { t, s, p, n, (capture, prefs, day) ->
            Data(Pool(s, p, t, n, capture.firstName), capture, prefs, day)
        }.flowOn(dispatcher).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val text = snapshotFlow { draft.line.text }.distinctUntilChanged()

    /** The notes' texts, read only while there are words to look for in them. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val bodies = text.map { t -> wordsOf(t).any { it.length >= 3 } }.distinctUntilChanged()
        .flatMapLatest { looking -> if (looking) notes.observeNotes() else flowOf(emptyList()) }

    private val reading = combine(data, text, place, page.map { it.picked }.distinctUntilChanged(), bodies) { d, t, at, picked, notes ->
        if (d == null || t.isBlank()) null else readingOf(d, t, d.pool.stillThere(at), picked, notes)
    }.flowOn(dispatcher)

    private val shown = combine(data, place) { d, at -> d?.let { shownOf(it, it.pool.stillThere(at)) } }.flowOn(dispatcher)

    val uiState: StateFlow<PoolUiState> = combine(shown, reading, page, data) { s, r, p, d ->
        if (s == null || d == null) PoolUiState()
        else s.copy(
            showDone = p.showDone, reading = r, picked = p.picked, added = p.added, newNote = p.newNote,
            opened = p.opened?.let { o -> d.pool.tasks.firstOrNull { it.id == o.id } }?.let { t ->
                d.pool.space(t.space)?.let { PoolTask(t, it, d.pool.subtasksOf(t.id)) }
            },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PoolUiState())

    private fun now() = LocalDateTime.now(clock)

    private fun shownOf(d: Data, at: PoolPlace): PoolUiState {
        val pool = d.pool
        val tag = pool.tag(at.tag)
        return PoolUiState(
            isLoading = false, place = at, spaces = pool.spaces, tag = tag, tags = pool.tagsIn(at),
            sections = poolSections(pool.tasksIn(at), d.today),
            notes = if (tag == null) emptyList() else (at.space?.let(::listOf) ?: tag.spaces).mapNotNull(pool::space).map { s ->
                pool.notesOf(tag.key, s.id).let { PoolNote(s, it.firstOrNull(), (it.size - 1).coerceAtLeast(0)) }
            },
            names = buildMap { pool.tasks.forEach { t -> pool.nameOf(t)?.let { put(t.id, projectSlug(it)) } } },
            progress = pool.tasks.filter { it.parentId != null }.groupBy { it.parentId!! }.mapValues { (_, l) -> l.count { it.done } to l.size },
            isNew = pool.tasks.isEmpty(), swipeLeft = d.prefs.swipeLeft, capture = d.capture, initials = d.prefs.initials, today = d.today,
        )
    }

    private fun readingOf(d: Data, text: String, at: PoolPlace, picked: SpaceId?, notes: List<Note>): PoolReading {
        val line = PoolLine(text, now(), d.capture.dayParts)
        val target = d.pool.targetOf(line, at, picked, d.capture.currentSpace)
        val adds = target?.takeIf { line.title.isNotEmpty() }
        return PoolReading(
            text, adds, adds?.let { t -> line.task(t.space.id).let { it.copy(who = personFor(t.space, d.capture.firstName, it.who)) } },
            d.pool.placeNamed(line)?.takeIf { it != at },
            d.pool.find(line, at, notes), d.pool.suggestionsFor(line, at, target?.space, d.today, picked),
        )
    }

    /** One change at a time: what follows starts from what the one before it saved. */
    private val writing = Mutex()

    private fun change(block: suspend (Data) -> Unit) {
        viewModelScope.launch { writing.withLock { block(data.first { it != null }!!) } }
    }

    fun onAction(action: PoolAction) {
        when (action) {
            is PoolAction.Written -> written(action.value)
            PoolAction.Entered -> enter()
            PoolAction.Cleared -> clear()
            is PoolAction.Suggested -> draft.line = written(action.suggestion.line + " ")
            is PoolAction.LineSpacePicked -> page.value = page.value.copy(picked = action.space)
            is PoolAction.Heard -> change { d -> addAll(d, action.texts) }
            is PoolAction.Went -> go(action.place)
            PoolAction.DoneShown -> page.value = page.value.copy(showDone = !page.value.showDone)
            PoolAction.AddedShown -> page.value = page.value.copy(added = null)
            PoolAction.NoteOpened -> page.value = page.value.copy(newNote = null)
            is PoolAction.NoteWanted -> change { d -> writeNote(d, action.space) }
            is PoolAction.Toggled -> tick(action.id, tree = false)
            is PoolAction.TreeCompleted -> tick(action.id, tree = true)
            is PoolAction.Swiped -> change { d ->
                val t = d.pool.tasks.firstOrNull { it.id == action.id } ?: return@change
                when (action.action) {
                    SwipeAction.Snooze -> commands.snooze(t, d.today)
                    SwipeAction.RemindLater -> commands.remindLater(t)
                    SwipeAction.Start -> commands.toggleStarted(t, now())
                    // asked on the screen: a tick with subtasks open, a date to pick
                    SwipeAction.Complete, SwipeAction.Day, SwipeAction.Deadline, SwipeAction.Off -> Unit
                }
            }
            is PoolAction.DatePicked -> change { d ->
                d.pool.tasks.firstOrNull { it.id == action.id }?.let { commands.setDate(it, action.date, action.isDay, d.today) }
            }
            is PoolAction.Opened -> change { d -> open(d, action.id) }
            is PoolAction.Edited -> draft.edit = action.value
            PoolAction.EditEntered -> change { keepEdit() }
            is PoolAction.DaySet -> change { d ->
                val o = page.value.opened ?: return@change
                draft.edit = written(reread(o).withDay(action.day?.let { plainDayWord(it, d.today) }))
                keepEdit()
            }
            is PoolAction.PersonSet -> change { d ->
                keepEdit()
                current()?.let { t -> tasks.update(t.copy(who = action.name)); reopen(d) }
            }
            is PoolAction.SpaceSet -> change { d ->
                keepEdit()
                move(d, action.space)
            }
            PoolAction.Closed -> change {
                keepEdit()
                page.value = page.value.copy(opened = null)
            }
            PoolAction.Deleted -> delete()
        }
    }

    // ---------- the line ----------

    private fun written(value: TextFieldValue) {
        val lines = value.text.split('\n').filter { it.isNotBlank() }
        when {
            '\n' !in value.text -> draft.line = value
            // a list pasted: one task to a line
            lines.size > 1 -> { clear(); change { d -> addAll(d, lines) } }
            // Enter on a keyboard that has no "Done"
            else -> { draft.line = written(lines.firstOrNull().orEmpty()); enter() }
        }
    }

    private fun clear() {
        draft.line = TextFieldValue("")
        page.value = page.value.copy(picked = null)
    }

    private fun go(to: PoolPlace) {
        saved[SPACE] = to.space?.value
        saved[TAG] = to.tag
        page.value = page.value.copy(showDone = false)
        clear()
    }

    private fun enter() {
        val text = draft.line.text
        if (text.isBlank()) return
        change { d ->
            // tapped twice: it is added already
            if (draft.line.text != text) return@change
            val line = PoolLine(text, now(), d.capture.dayParts)
            val at = here(d)
            d.pool.placeNamed(line)?.takeIf { it != at }?.let { return@change go(it) }
            if (line.title.isEmpty()) return@change
            val picked = page.value.picked
            clear()
            val (task, project) = add(d, line, at, picked) ?: return@change
            page.value = page.value.copy(added = task.id)
            val where = listOfNotNull(
                task.firstDay()?.let { dayLabel(it, d.today) }, (project?.name ?: task.tags.firstOrNull())?.let { "#" + projectSlug(it) }, d.pool.space(task.space)?.name?.takeIf { d.pool.spaces.size > 1 },
            )
            messages.show((listOf("Added") + where).joinToString(" · "), "Undo") { takeBack(listOf(task), listOfNotNull(project.takeIf { d.pool.projects.none { p -> p.id == project?.id } })) }
        }
    }

    private fun here(d: Data) = d.pool.stillThere(PoolPlace(saved.get<String>(SPACE)?.let(::SpaceId), saved[TAG]))

    private suspend fun add(d: Data, line: PoolLine, at: PoolPlace, picked: SpaceId?): Pair<Task, Project?>? {
        val target = d.pool.targetOf(line, at, picked, d.capture.currentSpace) ?: return null
        val written = line.task(target.space.id)
        val (project, tags) = called(target.space.id, listOfNotNull(target.name) + target.tags)
        val task = written.copy(projectId = project?.id, tags = tags, who = personFor(target.space, d.capture.firstName, written.who).ifEmpty { ME })
        val saved = tasks.add(task)
        if (saved.who.isEmpty()) messages.show("$PEOPLE_FULL. Saved for nobody")
        return saved to project
    }

    private suspend fun addAll(d: Data, texts: List<String>) {
        val at = here(d)
        val added = texts.map { PoolLine(it, now(), d.capture.dayParts) }.filter { it.title.isNotEmpty() }.mapNotNull { add(d, it, at, null) }
        if (added.isEmpty()) return
        page.value = page.value.copy(added = added.first().first.id)
        val fresh = added.mapNotNull { it.second }.distinct().filter { p -> d.pool.projects.none { it.id == p.id } }
        messages.show(if (added.size == 1) "Added “${added.single().first.title}”" else "${added.size} tasks added", "Undo") { takeBack(added.map { it.first }, fresh) }
    }

    /** What was just added goes, with the [projects] made for it when nothing else is in them. */
    private suspend fun takeBack(added: List<Task>, projects: List<Project>) {
        added.forEach { tasks.delete(it.id) }
        val used = tasks.getTasks().mapNotNull { it.projectId }.toSet() + notes.getNotes().mapNotNull { it.projectId }
        projects.filter { it.id !in used }.forEach { this.projects.delete(it.id) }
    }

    /**
     * The [names] called up in [space]: the first is a project, made if it isn't there; the others are tags. With no room
     * for a new project the first is a tag too: it is called up with "#" all the same.
     */
    private suspend fun called(space: SpaceId, names: List<String>): Pair<Project?, List<String>> {
        val first = names.firstOrNull() ?: return null to emptyList()
        return when (val result = projects.resolve(space, projectSlug(first))) {
            is AddProjectResult.Added -> result.project to capTags(names.drop(1))
            AddProjectResult.Full -> null to capTags(names)
        }
    }

    private suspend fun writeNote(d: Data, space: SpaceId) {
        val tag = d.pool.tag(here(d).tag) ?: return
        val (project, tags) = called(space, listOf(tag.name))
        val note = notes.add(Note(NoteId.new(), space, project?.name ?: tag.name, "", tags = tags, projectId = project?.id, createdAt = clock.instant()))
        page.value = page.value.copy(newNote = note.id)
    }

    // ---------- the list ----------

    private fun tick(id: TaskId, tree: Boolean) = change { d ->
        val all = d.pool.tasks
        val t = all.firstOrNull { it.id == id } ?: return@change
        val under = if (tree) all.descendantsOf(id).filter { !it.done }.map { it.id } else emptyList()
        // done, it leaves the list for its header: the toast has the way back
        commands.tick(t, all, listOf(id) + under, hideDone = !page.value.showDone, d.today) { if (tree) tasks.completeTree(id) else tasks.toggle(id) }
        if (page.value.opened?.id == id && !t.done) page.value = page.value.copy(opened = null)
    }

    // ---------- the open task ----------

    private suspend fun current(): Task? = page.value.opened?.let { tasks.getTask(it.id) }

    private fun reread(o: Opened) = PoolLine(draft.edit.text, o.at, o.dayParts)

    private fun lineFor(t: Task, d: Data, projectName: String?): String {
        val people = d.pool.space(t.space)?.people.orEmpty().map { it.name }
        return lineOf(t, projectName, t.who.takeIf { it.isNotEmpty() && it != ME }?.let { mentionOf(it, people) }, d.today)
    }

    private suspend fun open(d: Data, id: TaskId) {
        val t = tasks.getTask(id) ?: return
        val project = t.projectId?.let { p -> projects.getProjects().firstOrNull { it.id == p }?.name }
        val at = now()
        val line = lineFor(t, d, project)
        page.value = page.value.copy(opened = Opened(id, PoolLine(line, at, d.capture.dayParts), at, d.capture.dayParts))
        draft.edit = written(line)
    }

    /** The sheet starts again from the task as it was just saved. */
    private suspend fun reopen(d: Data) {
        page.value.opened?.let { open(d, it.id) }
    }

    /** What the edited line says differently goes to the task; the rest of the task stays as it is. */
    private suspend fun keepEdit() {
        val o = page.value.opened ?: return
        val after = reread(o)
        if (after.text == o.before.text) return
        val d = data.value ?: return
        val t = tasks.getTask(o.id) ?: return
        var edited = t.changed(o.before, after)
        if (after.names.map(::tagKey) != o.before.names.map(::tagKey)) {
            val (project, tags) = called(t.space, after.names)
            edited = edited.copy(projectId = project?.id, tags = tags)
        }
        if (after.who != o.before.who) edited = edited.copy(who = d.pool.space(t.space)?.let { personFor(it, d.capture.firstName, after.who.orEmpty()) }.orEmpty().ifEmpty { ME })
        if (edited != t) tasks.update(edited)
        reopen(d)
    }

    /** The open task and what is under it, in another space: with the project of the same name there, and its person if they are. */
    private suspend fun move(d: Data, to: SpaceId) {
        val t = current() ?: return
        val space = d.pool.space(to) ?: return
        if (t.space == to) return
        val name = t.projectId?.let { p -> projects.getProjects().firstOrNull { it.id == p }?.name }
        val (project, tags) = if (name == null) null to t.tags else called(to, listOf(name) + t.tags)
        (listOf(t) + tasks.getTasks().descendantsOf(t.id)).forEach { m ->
            tasks.update(
                m.copy(
                    space = to, projectId = project?.id.takeIf { m.projectId == t.projectId }, tags = if (m.id == t.id) tags else m.tags,
                    who = if (m.who == ME || space.people.any { it.name == m.who }) m.who else ME,
                ),
            )
        }
        reopen(d)
    }

    private fun delete() {
        val id = page.value.opened?.id ?: return
        page.value = page.value.copy(opened = null)
        appScope.launch {
            val under = tasks.getTasks().descendantsOf(id).isNotEmpty()
            val entry = if (under) tasks.deleteTree(id) else tasks.delete(id)
            if (entry != null) messages.show(if (under) "Deleted with its subtasks" else "Task deleted", "Undo") { trash.restore(entry) }
        }
    }

    companion object {
        private const val SPACE = "pool.space"
        private const val TAG = "pool.tag"

        fun factory(container: AppContainer) = viewModelFactory {
            initializer {
                PoolViewModel(
                    container.tasks, container.notes, container.spaces, container.projects, container.settings, container.today,
                    container.trash, container.messages, TaskCommands(container.tasks, container.messages, container.clock, container.celebrations),
                    container.appScope, createSavedStateHandle(), container.clock,
                )
            }
        }
    }
}

/** The tasks done, counted apart: they are listed only when asked for. */
val PoolUiState.done: Int get() = sections.firstOrNull { it.time == PoolTime.Done }?.tasks?.size ?: 0
