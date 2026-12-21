package me.pallino.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import me.pallino.AppContainer
import me.pallino.data.NavigationPreferences
import me.pallino.data.Project
import me.pallino.data.ProjectId
import me.pallino.data.Space
import me.pallino.data.Task
import me.pallino.data.TaskId
import me.pallino.data.notes.NoteHeader
import me.pallino.data.notes.NoteRepository
import me.pallino.data.projects.ProjectRepository
import me.pallino.data.settings.AppSettings
import me.pallino.data.settings.HomeSection
import me.pallino.data.settings.SettingsRepository
import me.pallino.data.spaces.SpaceRepository
import me.pallino.data.tasks.TaskRepository
import me.pallino.data.time.TodayRepository
import me.pallino.logic.DayFilter
import me.pallino.logic.firstDay
import me.pallino.logic.notes.lastWrittenFirst
import me.pallino.logic.timeOf
import me.pallino.ui.notes.NoteCardUi
import me.pallino.ui.notes.noteCardUi
import me.pallino.ui.tasks.TaskCommands
import java.time.LocalDate

/** How many tasks and notes each part of Home shows; the rest are a tap away, in Tasks and Notes. */
const val HOME_TASKS = 5
const val HOME_OVERDUE = 3
const val HOME_NOTES = 5

/** Some tasks of a part of Home, and how many there are in all. */
data class HomeTasks(val tasks: List<Task> = emptyList(), val count: Int = 0)

data class HomeUiState(
    val isLoading: Boolean = true,
    val today: LocalDate = LocalDate.MIN,
    /** What the user wants to see here. */
    val sections: Set<HomeSection> = emptySet(),
    /** The open tasks whose day or deadline has gone, the longest overdue first. */
    val overdue: HomeTasks = HomeTasks(),
    /** Today's open tasks (their day or their deadline), by time. */
    val due: HomeTasks = HomeTasks(),
    /** The open tasks of the next six days, by day and time. */
    val next: HomeTasks = HomeTasks(),
    /** The notes written last, newest first. */
    val recent: List<NoteCardUi> = emptyList(),
    /** The notes with items still to tick, the ones written last first. */
    val unfinished: List<NoteCardUi> = emptyList(),
    val spaces: List<Space> = emptyList(),
    val projectNames: Map<ProjectId, String> = emptyMap(),
    val projectIcons: Map<ProjectId, String> = emptyMap(),
    val navigation: NavigationPreferences = NavigationPreferences(),
)

sealed interface HomeAction {
    /** A task ticked: it leaves the list, and the toast has Undo. */
    data class Toggled(val id: TaskId) : HomeAction
    /** A part of Home wanted there, or not. */
    data class SectionShown(val section: HomeSection, val shown: Boolean) : HomeAction
}

/** Home (~): what the user wants to see of the tasks and the notes, of every space. */
class HomeViewModel(
    private val tasks: TaskRepository,
    notes: NoteRepository,
    spaces: SpaceRepository,
    projects: ProjectRepository,
    private val settings: SettingsRepository,
    today: TodayRepository,
    private val commands: TaskCommands,
    compute: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private data class Lists(val tasks: List<Task>, val notes: List<NoteHeader>, val spaces: List<Space>, val projects: List<Project>)

    private val lists = combine(tasks.observeTasks(), notes.observeNoteHeaders(), spaces.observeSpaces(), projects.observeProjects(), ::Lists)

    val uiState: StateFlow<HomeUiState> = combine(lists, today.observeToday(), settings.observeSettings(), ::state)
        .flowOn(compute)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    private fun state(l: Lists, day: LocalDate, settings: AppSettings): HomeUiState {
        val known = l.spaces.map { it.id }.toSet()
        val open = l.tasks.filter { !it.done && it.space in known }
        // the ones with a time first, by it; then by priority
        val inTheDay = compareBy<Task>({ timeOf(it.time) == null }, { timeOf(it.time) }, { it.prio })
        // a task is there once: with today's when it is due today, though its day has gone
        val due = open.filter { DayFilter.Today.matches(it, day) }.sortedWith(inTheDay)
        val overdue = (open - due.toSet()).filter { DayFilter.Overdue.matches(it, day) }
            .sortedWith(compareBy({ it.firstDay() }, { it.prio }))
        val next = (open - due.toSet() - overdue.toSet()).filter { DayFilter.Week.matches(it, day) }
            .sortedWith(compareBy<Task> { it.firstDay() }.then(inTheDay))
        val written = l.notes.filter { !it.archived && !it.isTemplate && it.space in known }.lastWrittenFirst()
        return HomeUiState(
            isLoading = false, today = day, sections = settings.homeSections,
            overdue = HomeTasks(overdue.take(HOME_OVERDUE), overdue.size),
            due = HomeTasks(due.take(HOME_TASKS), due.size),
            next = HomeTasks(next.take(HOME_TASKS), next.size),
            recent = written.take(HOME_NOTES).map(::noteCardUi),
            unfinished = written.filter { it.todoTotal > it.todoDone }.take(HOME_NOTES).map(::noteCardUi),
            spaces = l.spaces, projectNames = l.projects.associate { it.id to it.name }, projectIcons = l.projects.associate { it.id to it.icon },
            navigation = settings.navigation,
        )
    }

    fun onAction(action: HomeAction) {
        val s = uiState.value
        when (action) {
            is HomeAction.Toggled -> viewModelScope.launch {
                val t = tasks.getTask(action.id) ?: return@launch
                commands.tick(t, tasks.getTasks(), listOf(t.id), hideDone = true, today = s.today) { tasks.toggle(t.id) }
            }
            is HomeAction.SectionShown -> viewModelScope.launch {
                settings.updateSettings {
                    it.copy(homeSections = if (action.shown) it.homeSections + action.section else it.homeSections - action.section)
                }
            }
        }
    }

    companion object {
        fun factory(container: AppContainer) = viewModelFactory {
            initializer {
                HomeViewModel(
                    container.tasks, container.notes, container.spaces, container.projects, container.settings, container.today,
                    TaskCommands(container.tasks, container.messages, container.clock, container.celebrations),
                )
            }
        }
    }
}
