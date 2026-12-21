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
import me.pallino.data.settings.SettingsRepository
import me.pallino.data.settings.TasksPreferences
import me.pallino.data.spaces.SpaceRepository
import me.pallino.data.tasks.TaskRepository
import me.pallino.data.time.TodayRepository
import me.pallino.logic.DayFilter
import me.pallino.logic.timeOf
import me.pallino.ui.notes.NoteCardUi
import me.pallino.ui.notes.noteCardUi
import me.pallino.ui.tasks.TaskCommands
import java.time.Instant
import java.time.LocalDate

/** How many of today's tasks and of the latest notes Home shows; the rest are a tap away, in Tasks and Notes. */
const val HOME_TASKS = 5
const val HOME_NOTES = 5

data class HomeUiState(
    val isLoading: Boolean = true,
    val today: LocalDate = LocalDate.MIN,
    /** Today's open tasks (their day or their deadline), the first [HOME_TASKS] by time; [todayCount] counts them all. */
    val todayTasks: List<Task> = emptyList(),
    val todayCount: Int = 0,
    /** The notes written last, newest first. */
    val recent: List<NoteCardUi> = emptyList(),
    val spaces: List<Space> = emptyList(),
    val projectNames: Map<ProjectId, String> = emptyMap(),
    val projectIcons: Map<ProjectId, String> = emptyMap(),
    val navigation: NavigationPreferences = NavigationPreferences(),
)

sealed interface HomeAction {
    /** A task of today ticked: it leaves the list, and the toast has Undo. */
    data class Toggled(val id: TaskId) : HomeAction
}

/** Home (~): what is on today and the notes written last, beside the folders of the tasks, the notes and the spaces. */
class HomeViewModel(
    private val tasks: TaskRepository,
    notes: NoteRepository,
    spaces: SpaceRepository,
    projects: ProjectRepository,
    settings: SettingsRepository,
    today: TodayRepository,
    private val commands: TaskCommands,
    compute: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private data class Lists(val tasks: List<Task>, val notes: List<NoteHeader>, val spaces: List<Space>, val projects: List<Project>)

    private val lists = combine(tasks.observeTasks(), notes.observeNoteHeaders(), spaces.observeSpaces(), projects.observeProjects(), ::Lists)

    val uiState: StateFlow<HomeUiState> = combine(lists, today.observeToday(), settings.observeTasksPreferences()) { l, day, prefs -> state(l, day, prefs) }
        .flowOn(compute)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    private fun state(l: Lists, day: LocalDate, prefs: TasksPreferences): HomeUiState {
        val known = l.spaces.map { it.id }.toSet()
        val open = l.tasks.filter { !it.done && it.space in known && DayFilter.Today.matches(it, day) }
            // the ones with a time first, by it; then by priority
            .sortedWith(compareBy<Task>({ timeOf(it.time) == null }, { timeOf(it.time) }, { it.prio }))
        val recent = l.notes.filter { !it.archived && !it.isTemplate && it.space in known }
            .sortedByDescending { it.updatedAt ?: it.createdAt ?: Instant.EPOCH }
            .take(HOME_NOTES)
            .map(::noteCardUi)
        return HomeUiState(
            isLoading = false, today = day, todayTasks = open.take(HOME_TASKS), todayCount = open.size, recent = recent,
            spaces = l.spaces, projectNames = l.projects.associate { it.id to it.name }, projectIcons = l.projects.associate { it.id to it.icon },
            navigation = prefs.navigation,
        )
    }

    fun onAction(action: HomeAction) {
        val s = uiState.value
        when (action) {
            is HomeAction.Toggled -> viewModelScope.launch {
                val t = tasks.getTask(action.id) ?: return@launch
                commands.tick(t, tasks.getTasks(), listOf(t.id), hideDone = true, today = s.today) { tasks.toggle(t.id) }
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
