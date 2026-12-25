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
import me.pallino.data.NoteId
import me.pallino.data.Project
import me.pallino.data.ProjectId
import me.pallino.data.Space
import me.pallino.data.SpaceId
import me.pallino.data.SwipeAction
import me.pallino.data.Task
import me.pallino.data.TaskId
import me.pallino.data.ai.AiEngine
import me.pallino.data.notes.NoteRepository
import me.pallino.data.projects.AddProjectResult
import me.pallino.data.projects.ProjectRepository
import me.pallino.data.settings.CapturePreferences
import me.pallino.data.settings.DayParts
import me.pallino.data.settings.SavedTaskFilter
import me.pallino.data.settings.SettingsRepository
import me.pallino.data.settings.TaskGrouping
import me.pallino.data.settings.TasksPreferences
import me.pallino.data.spaces.SpaceRepository
import me.pallino.data.tasks.TaskRepository
import me.pallino.data.time.TodayRepository
import me.pallino.data.trash.TrashRepository
import me.pallino.logic.TaskFilters
import me.pallino.logic.buildNote
import me.pallino.logic.dayLabel
import me.pallino.logic.firstDay
import me.pallino.logic.mentionOf
import me.pallino.logic.personFor
import me.pallino.logic.pool.LeftOnAdd
import me.pallino.logic.pool.Pool
import me.pallino.logic.pool.PoolFinding
import me.pallino.logic.pool.PoolLine
import me.pallino.logic.pool.PoolPlace
import me.pallino.logic.pool.PoolSection
import me.pallino.logic.pool.PoolStats
import me.pallino.logic.pool.PoolSuggestion
import me.pallino.logic.pool.PoolTag
import me.pallino.logic.pool.PoolTarget
import me.pallino.logic.pool.ReadSpokenTasks
import me.pallino.logic.pool.SpokenEdit
import me.pallino.logic.pool.SpokenTask
import me.pallino.logic.pool.changed
import me.pallino.logic.pool.groupingsIn
import me.pallino.logic.pool.lineOf
import me.pallino.logic.pool.plainDayWord
import me.pallino.logic.pool.sections
import me.pallino.logic.pool.stats
import me.pallino.logic.pool.suggestionsFor
import me.pallino.logic.pool.tagKey
import me.pallino.logic.pool.wholeLineOf
import me.pallino.logic.pool.wordsOf
import me.pallino.logic.projectSlug
import me.pallino.logic.tasks.descendantsOf
import me.pallino.ui.common.Messages
import me.pallino.ui.spaces.PEOPLE_FULL
import me.pallino.ui.spaces.PROJECTS_FULL
import me.pallino.ui.tasks.TaskCommands
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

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
    /** The space its "#" or "@" calls for; null when the words name none, and the task only goes where it usually would. */
    val named: Space? = null,
    /** What the notes are looked for by: the words, and the projects its "#" may be (null without one). */
    val noteWords: List<String> = emptyList(),
    val projects: Set<ProjectId>? = null,
) {
    /** A person, or a priority, looks for tasks only: it would find every note. */
    val findsNotes: Boolean get() = noteWords.isNotEmpty() || projects != null
}

/** The task whose sheet is open, as it is now. */
data class PoolTask(val task: Task, val space: Space, val subtasks: List<Task>)

data class PoolUiState(
    val isLoading: Boolean = true,
    val place: PoolPlace = PoolPlace(),
    val spaces: List<Space> = emptyList(),
    /** The tag chosen, which only its tasks are shown for, or null. */
    val tag: PoolTag? = null,
    /** The tags to choose from here, the ones with most to do first. */
    val tags: List<PoolTag> = emptyList(),
    /** And everywhere, whatever is shown. */
    val allTags: List<PoolTag> = emptyList(),
    val sections: List<PoolSection> = emptyList(),
    /** What the list is divided by, and what else it can be here. */
    val grouping: TaskGrouping = TaskGrouping.Default,
    val groupings: List<TaskGrouping> = emptyList(),
    /** What the list is narrowed to besides its space and project, while the app is open, and what of it the user kept. */
    val filters: TaskFilters = TaskFilters(),
    val savedFilters: List<SavedTaskFilter> = emptyList(),
    /** Who else the tasks here can be for. */
    val people: List<String> = emptyList(),
    /** The tasks done are listed too, under their header. */
    val showDone: Boolean = false,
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
    val swipeLeft: SwipeAction = SwipeAction.Off,
    val capture: CapturePreferences = CapturePreferences(),
    val initials: String = "",
    val today: LocalDate = LocalDate.ofEpochDay(0),
    /** The task just written, for the list to go to it. */
    val added: TaskId? = null,
    /** All the tasks in numbers, for the user's page. */
    val stats: PoolStats = PoolStats(),
    /** What is shown of them, in numbers. */
    val here: PoolStats = PoolStats(),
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
    /** Heard by voice so far, while one goes on ([Rambler]). */
    data class Hearing(val words: String) : PoolAction
    /** Heard by voice, to the end: the tasks in it are found, with the ones said before ([Spoken]). */
    data class Said(val words: String) : PoolAction
    /** One of them is left out ([SpokenCard.id]). */
    data class SpokenDropped(val id: Int) : PoolAction
    /** It goes to that space, whatever was understood. */
    data class SpokenSpacePicked(val id: Int, val space: SpaceId) : PoolAction
    /** One of them is opened, to change it: its line, and what is under it. */
    data class SpokenOpened(val id: Int) : PoolAction
    data class SpokenWritten(val value: TextFieldValue) : PoolAction
    data class SpokenDescribed(val value: TextFieldValue) : PoolAction
    /** It is closed, and what was changed is kept. */
    data object SpokenKept : PoolAction
    /** The ones left are added. */
    data object SpokenAdded : PoolAction
    data object SpokenClosed : PoolAction

    data class Went(val place: PoolPlace) : PoolAction
    data class GroupedBy(val grouping: TaskGrouping) : PoolAction
    /** The filters changed from what they are when it gets there, so that one tap after another loses nothing. */
    data class Filtered(val change: (TaskFilters) -> TaskFilters) : PoolAction {
        constructor(filters: TaskFilters) : this({ filters })
    }
    /** Keeps the filters there are now as [name], in the place of the ones with that name. */
    data class FilterKept(val name: String) : PoolAction
    data class FilterRenamed(val id: String, val name: String) : PoolAction
    data class FilterDeleted(val id: String) : PoolAction
    data object DoneShown : PoolAction
    data class Toggled(val id: TaskId) : PoolAction
    /** A task and what is under it, done together. */
    data class TreeCompleted(val id: TaskId) : PoolAction
    data class Swiped(val id: TaskId, val action: SwipeAction) : PoolAction
    data class DatePicked(val id: TaskId, val date: LocalDate, val isDay: Boolean) : PoolAction
    /** The list has gone to the task just written ([PoolUiState.added]). */
    data object AddedShown : PoolAction

    data class Opened(val id: TaskId) : PoolAction
    data class Edited(val value: TextFieldValue) : PoolAction
    /** What was edited is kept. */
    data object EditEntered : PoolAction
    data class DaySet(val day: LocalDate?) : PoolAction
    data class PersonSet(val name: String) : PoolAction
    /** 1 is the most urgent; 4 is none. */
    data class PrioritySet(val priority: Int) : PoolAction
    data object Closed : PoolAction
    data object Deleted : PoolAction
}

/**
 * The pool: every task in one list by time, and one line that writes, finds and opens. It is made of what the other pages
 * have (tasks, projects, spaces) through the same repositories; what "#" means and where a line goes is [Pool]'s.
 */
class PoolViewModel(
    private val tasks: TaskRepository,
    private val notes: NoteRepository,
    spaces: SpaceRepository,
    private val projects: ProjectRepository,
    private val settings: SettingsRepository,
    today: TodayRepository,
    private val trash: TrashRepository,
    private val messages: Messages,
    private val commands: TaskCommands,
    private val readSpoken: ReadSpokenTasks,
    /** The app's: a deletion ends even if the page is left. */
    private val appScope: CoroutineScope,
    private val saved: SavedStateHandle,
    private val clock: Clock = Clock.systemDefaultZone(),
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
    leftOnAdd: LeftOnAdd? = null,
) : ViewModel() {
    val draft = PoolDraft()

    init {
        if (leftOnAdd != null) viewModelScope.launch {
            val left = leftOnAdd() ?: return@launch
            if (left.task.isNotEmpty() && draft.line.text.isEmpty()) draft.line = written(left.task)
            if (left.note != null) messages.show("The note you were writing is with the others")
        }
    }

    private data class Data(val pool: Pool, val capture: CapturePreferences, val prefs: TasksPreferences, val today: LocalDate)

    /** The one place where a task's sheet starts from: the line it was opened as, read at one moment. */
    private data class Opened(val id: TaskId, val before: PoolLine, val at: LocalDateTime, val dayParts: DayParts)

    private data class Page(val showDone: Boolean = false, val picked: SpaceId? = null, val opened: Opened? = null, val added: TaskId? = null, val filters: TaskFilters = TaskFilters())

    private val page = MutableStateFlow(Page())

    /** Where one is: outlives the process, as the list is found again as it was left. */
    private val place = combine(saved.getStateFlow<String?>(SPACE, null), saved.getStateFlow<String?>(TAG, null)) { s, t -> PoolPlace(s?.let(::SpaceId), t) }

    private val preferences = combine(settings.observeCapturePreferences(), settings.observeTasksPreferences(), today.observeToday(), ::Triple)
    private val data: StateFlow<Data?> =
        combine(tasks.observeTasks(), spaces.observeSpaces(), projects.observeProjects(), preferences) { t, s, p, (capture, prefs, day) ->
            Data(Pool(s, p, t, capture.firstName), capture, prefs, day)
        }.flowOn(dispatcher).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val text = snapshotFlow { draft.line.text }.distinctUntilChanged()

    private val reading = combine(data, text, place, page.map { it.picked }.distinctUntilChanged()) { d, t, at, picked ->
        if (d == null || t.isBlank()) null else readingOf(d, t, d.pool.stillThere(at), picked)
    }.flowOn(dispatcher)

    private val shown = combine(data, place, page.map { it.filters }.distinctUntilChanged()) { d, at, f -> d?.let { shownOf(it, it.pool.stillThere(at), f) } }.flowOn(dispatcher)

    val uiState: StateFlow<PoolUiState> = combine(shown, reading, page, data) { s, r, p, d ->
        if (s == null || d == null) PoolUiState()
        else s.copy(
            filters = p.filters, showDone = p.showDone, reading = r, picked = p.picked, added = p.added,
            opened = p.opened?.let { o -> d.pool.tasks.firstOrNull { it.id == o.id } }?.let { t ->
                d.pool.space(t.space)?.let { PoolTask(t, it, d.pool.subtasksOf(t.id)) }
            },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PoolUiState())

    private fun now() = LocalDateTime.now(clock)

    /** Whether [t] is among what [filters] let through; what is done is with the others, under Done. */
    private fun passes(t: Task, filters: TaskFilters, today: LocalDate) = filters.copy(hideDone = false).matches(t, today, now())

    private fun shownOf(d: Data, at: PoolPlace, filters: TaskFilters): PoolUiState {
        val pool = d.pool
        // a subtask let through without its task has a row of its own
        val here = if (filters.any) Pool(pool.spaces, pool.projects, pool.tasks.filter { passes(it, filters, d.today) }) else pool
        val tag = here.tag(at.tag)
        val groupings = pool.groupingsIn(at)
        // the one chosen says nothing here: a project has no projects in it
        val grouping = d.prefs.grouping.takeIf { it in groupings } ?: TaskGrouping.Default
        return PoolUiState(
            isLoading = false, place = at, spaces = pool.spaces, tag = tag, tags = pool.tagsIn(at), allTags = pool.tags,
            sections = here.sections(at, grouping, d.today), grouping = grouping, groupings = groupings,
            savedFilters = d.prefs.savedFilters.all,
            people = (pool.spaces.filter { at.space == null || it.id == at.space }.flatMap { s -> s.people.map { it.name } } + listOfNotNull(filters.who?.takeIf { it != ME && it.isNotEmpty() })).distinct(),
            names = buildMap { pool.tasks.forEach { t -> pool.nameOf(t)?.let { put(t.id, projectSlug(it)) } } },
            progress = pool.tasks.filter { it.parentId != null }.groupBy { it.parentId!! }.mapValues { (_, l) -> l.count { it.done } to l.size },
            isNew = pool.tasks.isEmpty(), swipeLeft = d.prefs.swipeLeft, capture = d.capture, initials = d.prefs.initials, today = d.today, stats = pool.stats(d.today), here = here.stats(d.today, at),
        )
    }

    private fun readingOf(d: Data, text: String, at: PoolPlace, picked: SpaceId?): PoolReading {
        val line = PoolLine(text, now(), d.capture.dayParts)
        val target = d.pool.targetOf(line, at, picked, d.capture.currentSpace)
        val opens = d.pool.placeNamed(line)?.takeIf { it != at }
        val named = line.name?.let(::tagKey)?.let { key -> d.pool.projects.filter { tagKey(it.name).startsWith(key) }.mapTo(mutableSetOf()) { it.id } }
        val adds = target?.takeIf { line.title.isNotEmpty() }
        return PoolReading(
            text, adds, adds?.let { t -> line.task(t.space.id).let { it.copy(who = personFor(t.space, d.capture.firstName, it.who)) } },
            opens,
            d.pool.find(line, at), d.pool.suggestionsFor(line, at, target?.space, d.today, picked),
            named = target?.space?.takeIf { line.name != null || line.who != null }, noteWords = wordsOf(line.words), projects = named,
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
            is PoolAction.Hearing -> rambler.hear(action.words)
            is PoolAction.Said -> rambler.heard(action.words)
            is PoolAction.SpokenDropped -> rambler.leaveOut(action.id)
            is PoolAction.SpokenSpacePicked -> rambler.pick(action.id, action.space)
            is PoolAction.SpokenOpened -> openSpoken(action.id)
            is PoolAction.SpokenWritten -> draft.card = draft.card?.copy(line = action.value.copy(text = action.value.text.replace('\n', ' ')))
            is PoolAction.SpokenDescribed -> draft.card = draft.card?.copy(desc = action.value)
            PoolAction.SpokenKept -> keepSpoken()
            PoolAction.SpokenAdded -> addSpoken()
            PoolAction.SpokenClosed -> closeSpoken()
            is PoolAction.Went -> go(action.place)
            is PoolAction.GroupedBy -> viewModelScope.launch { settings.setTaskGrouping(action.grouping) }
            is PoolAction.Filtered -> page.value = page.value.copy(filters = action.change(page.value.filters))
            is PoolAction.FilterKept -> page.value.filters.let { now -> viewModelScope.launch { settings.updateSavedTaskFilters { it.with(SavedTaskFilter(action.name, now)) } } }
            is PoolAction.FilterRenamed -> viewModelScope.launch {
                settings.updateSavedTaskFilters { kept -> kept.all.firstOrNull { it.id == action.id }?.let { kept.with(it.copy(name = action.name)) } ?: kept }
            }
            is PoolAction.FilterDeleted -> appScope.launch {
                var gone: IndexedValue<SavedTaskFilter>? = null
                settings.updateSavedTaskFilters { kept ->
                    gone = kept.all.withIndex().firstOrNull { it.value.id == action.id }
                    kept.without(action.id)
                }
                gone?.let { (at, filter) -> messages.show("“${filter.name}” deleted", "Undo") { settings.updateSavedTaskFilters { it.with(filter, at) } } }
            }
            PoolAction.DoneShown -> page.value = page.value.copy(showDone = !page.value.showDone)
            PoolAction.AddedShown -> page.value = page.value.copy(added = null)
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
            is PoolAction.PrioritySet -> change {
                val o = page.value.opened ?: return@change
                draft.edit = written(reread(o).withPriority(action.priority.takeIf { it < 4 }))
                keepEdit()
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
            // a text pasted is a list of tasks, one to a line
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
            val (task, project, noRoom) = add(d, line, at, picked) ?: return@change
            page.value = page.value.copy(added = task.id)
            // it is there, only not in what one is looking at
            val hidden = page.value.filters.let { it.any && !passes(task, it, d.today) }
            messages.show(if (noRoom) NO_ROOM else addedSaid(d, task.firstDay(), project, task.space) + if (hidden) " · Hidden by the filters" else "", "Undo") { takeBack(listOf(task), listOfNotNull(freshIn(d, project))) }
        }
    }

    /** "Added · Tomorrow · #Thesis · University". */
    private fun addedSaid(d: Data, day: LocalDate?, project: Project?, space: SpaceId): String = listOfNotNull(
        "Added", day?.let { dayLabel(it, d.today) }, project?.name?.let { "#" + projectSlug(it) }, d.pool.space(space)?.name?.takeIf { d.pool.spaces.size > 1 },
    ).joinToString(" · ")

    /** [project], if it was made for what was just written. */
    private fun freshIn(d: Data, project: Project?): Project? = project?.takeIf { d.pool.projects.none { p -> p.id == it.id } }

    /** An empty note to write on its own page, in the space and the project shown. Null with no space to put it in. */
    suspend fun newNote(): NoteId? = writing.withLock {
        val d = data.first { it != null }!!
        val target = d.pool.targetOf(PoolLine("", now(), d.capture.dayParts), here(d), usual = d.capture.currentSpace) ?: return@withLock null
        val project = target.name?.let { called(target.space.id, it) }
        if (target.name != null && project == null) messages.show(NO_ROOM)
        notes.add(buildNote(target.space.id, "", "").copy(projectId = project?.id)).id
    }

    private fun here(d: Data) = d.pool.stillThere(PoolPlace(saved.get<String>(SPACE)?.let(::SpaceId), saved[TAG]))

    /** A task added, in its [project]; [noRoom]: the space can't have one more, so it is in none. */
    private data class Added(val task: Task, val project: Project?, val noRoom: Boolean)

    private suspend fun add(d: Data, line: PoolLine, at: PoolPlace, picked: SpaceId?): Added? {
        val target = d.pool.targetOf(line, at, picked, d.capture.currentSpace) ?: return null
        return add(d, target, line.task(target.space.id))
    }

    private suspend fun add(d: Data, target: PoolTarget, written: Task): Added {
        val project = target.name?.let { called(target.space.id, it) }
        val task = written.copy(projectId = project?.id, who = personFor(target.space, d.capture.firstName, written.who).ifEmpty { ME })
        val saved = tasks.add(task)
        if (saved.who.isEmpty()) messages.show("$PEOPLE_FULL. Saved for nobody")
        return Added(saved, project, noRoom = target.name != null && project == null)
    }

    private suspend fun addAll(d: Data, texts: List<String>) {
        val at = here(d)
        val added = texts.map { PoolLine(it, now(), d.capture.dayParts) }.filter { it.title.isNotEmpty() }.mapNotNull { add(d, it, at, null) }
        sayAdded(d, added)
    }

    private fun sayAdded(d: Data, added: List<Added>) {
        if (added.isEmpty()) return
        page.value = page.value.copy(added = added.first().task.id)
        val fresh = added.mapNotNull { it.project }.distinct().filter { p -> d.pool.projects.none { it.id == p.id } }
        messages.show(if (added.size == 1) "Added “${added.single().task.title}”" else "${added.size} tasks added", "Undo") { takeBack(added.map { it.task }, fresh) }
    }

    // ---------- spoken ----------

    private val rambler = Rambler(
        viewModelScope,
        read = { said, rules ->
            val d = data.first { it != null }!!
            // chosen on the sheet before speaking, it is the only one there is
            val spaces = page.value.picked?.let { id -> d.pool.spaces.filter { it.id == id } } ?: d.pool.spaces
            readSpoken(said, spaces, d.pool.projects, here(d).space, rules)
        },
        inCloud = { readSpoken.engineFor() is AiEngine.Cloud },
        place = ::placed,
    )

    /** The tasks spoken, before they are added; null when none are. */
    val spoken: StateFlow<Spoken?> = rambler.spoken

    /** Where each goes: the space picked on it, or on the sheet; or the one the AI understood; or what its "#" and "@" say, as on the line. */
    private suspend fun placed(tasks: List<SpokenTask>, picked: List<SpaceId?>): List<SpokenCard> {
        val d = data.first { it != null }!!
        val cards = mutableListOf<SpokenCard>()
        tasks.forEachIndexed { i, t ->
            val chosen = picked[i]?.takeIf { d.pool.space(it) != null }
            val space = chosen ?: page.value.picked ?: t.space
            fun isElsewhere(tag: String?) = space != null && d.pool.tag(tag)?.let { it.projectIn(space) == null } == true
            // moved to another space it leaves its project, which isn't made again there; nor is the one looked at
            val name = t.name?.takeUnless { it.isEmpty() || chosen != null && isElsewhere(tagKey(it)) }
            val at = here(d).let { if (t.name?.isEmpty() == true || isElsewhere(it.tag)) it.copy(tag = null) else it }
            val anchor = PoolLine(listOfNotNull(name?.let { "#" + projectSlug(it) }, t.task.who.takeIf { it.isNotEmpty() }?.let { "@" + it.substringBefore(' ') }).joinToString(" "), now(), d.capture.dayParts)
            // what is under a task goes with it
            val target = t.parent?.let { cards[it].target } ?: d.pool.targetOf(anchor, at, space, d.capture.currentSpace) ?: return emptyList()
            cards += SpokenCard(t, target, personFor(target.space, d.capture.firstName, t.task.who))
        }
        return cards
    }

    private fun openSpoken(id: Int) {
        val d = data.value ?: return
        val card = rambler.card(id) ?: return
        val at = now()
        val mention = card.who.takeIf { it.isNotEmpty() && it != ME }?.let { who -> mentionOf(who, card.target.space.people.map { it.name }) }
        // what is under a task goes with it, whatever its project
        val project = card.target.name.takeIf { card.task.parent == null }
        draft.card = CardDraft(id, wholeLineOf(card.task.task, project, mention, at) { PoolLine(it, at, d.capture.dayParts) }, card.task.task.desc, at, d.capture.dayParts)
    }

    private fun keepSpoken() {
        val open = draft.card ?: return
        draft.card = null
        val d = data.value ?: return
        val card = rambler.card(open.id) ?: return
        val edit = SpokenEdit(open.before, open.after, open.desc.text.trim().takeIf { it != open.descBefore })
        if (edit.isEmpty) return
        // a project, or a person, that is only elsewhere takes it there, as on the line
        val calls = listOfNotNull(edit.name?.ifEmpty { null }?.let { "#$it" }, edit.who?.ifEmpty { null }?.let { "@$it" }).joinToString(" ")
        val now = card.target.space.id
        val space = d.pool.targetOf(PoolLine(calls, now(), d.capture.dayParts), PoolPlace(now))?.space?.id
        rambler.change(open.id, edit, space.takeIf { it != now })
    }

    /** A slip of the finger doesn't lose all that was said. */
    private fun closeSpoken() {
        val left = rambler.spoken.value?.cards.orEmpty().size
        rambler.close()?.let { messages.show(when (left) { 0 -> "What you said wasn’t added"; 1 -> "The task wasn’t added"; else -> "The $left tasks weren’t added" }, "Undo", it) }
    }

    private fun addSpoken() {
        val cards = rambler.spoken.value?.takeIf { !it.reading }?.cards ?: return
        rambler.close()
        clear()
        change { d ->
            val added = mutableListOf<Added>()
            cards.forEach { (t, shown, _) ->
                // the space can be gone since it was shown
                val target = shown.takeIf { d.pool.space(it.space.id) != null } ?: d.pool.targetOf(PoolLine("", now(), d.capture.dayParts), here(d), usual = d.capture.currentSpace) ?: return@change
                added += add(d, target, t.task.copy(space = target.space.id, parentId = t.parent?.let { added[it].task.id }))
            }
            sayAdded(d, added)
        }
    }

    /** What was just added goes, with the [projects] made for it when nothing else is in them. */
    private suspend fun takeBack(added: List<Task>, projects: List<Project>) {
        added.forEach { tasks.delete(it.id) }
        val used = tasks.getTasks().mapNotNull { it.projectId }.toSet() + notes.getNotes().mapNotNull { it.projectId }
        projects.filter { it.id !in used }.forEach { this.projects.delete(it.id) }
    }

    /** The project called [name] in [space], made if it isn't there; null when there is no room for a new one. */
    private suspend fun called(space: SpaceId, name: String): Project? = (projects.resolve(space, projectSlug(name)) as? AddProjectResult.Added)?.project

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
        if (after.name?.let(::tagKey) != o.before.name?.let(::tagKey)) {
            val project = after.name?.let { called(t.space, it) }
            // no room for a new one: it stays where it was
            if (after.name != null && project == null) messages.show(PROJECTS_FULL) else edited = edited.copy(projectId = project?.id)
        }
        if (after.who != o.before.who) edited = edited.copy(who = d.pool.space(t.space)?.let { personFor(it, d.capture.firstName, after.who.orEmpty()) }.orEmpty().ifEmpty { ME })
        if (edited != t) tasks.update(edited)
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
        private const val NO_ROOM = "$PROJECTS_FULL. Saved without it"

        fun factory(container: AppContainer) = viewModelFactory {
            initializer {
                PoolViewModel(
                    container.tasks, container.notes, container.spaces, container.projects, container.settings, container.today,
                    container.trash, container.messages, TaskCommands(container.tasks, container.messages, container.clock, container.celebrations),
                    ReadSpokenTasks(container.settings, container.ai, container.clock),
                    container.appScope, createSavedStateHandle(), container.clock,
                    leftOnAdd = container.drafts?.let { LeftOnAdd(it, container.notes, container.spaces, container.settings) },
                )
            }
        }
    }
}

/** The tasks done, counted apart: they are listed only when asked for. */
val PoolUiState.done: Int get() = sections.firstOrNull { it.isDone }?.tasks?.size ?: 0
