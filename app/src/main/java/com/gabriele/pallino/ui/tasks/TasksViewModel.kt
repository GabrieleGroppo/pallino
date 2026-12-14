package com.gabriele.pallino.ui.tasks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.gabriele.pallino.AppContainer
import com.gabriele.pallino.data.NavigationPreferences
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.Project
import com.gabriele.pallino.data.ProjectId
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.SwipeAction
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.TaskId
import com.gabriele.pallino.data.notes.NoteRepository
import com.gabriele.pallino.data.projects.ProjectRepository
import com.gabriele.pallino.data.settings.SettingsRepository
import com.gabriele.pallino.data.settings.TasksPreferences
import com.gabriele.pallino.data.spaces.SpaceRepository
import com.gabriele.pallino.data.tasks.TaskRepository
import com.gabriele.pallino.data.time.TodayRepository
import com.gabriele.pallino.logic.TaskFilters
import com.gabriele.pallino.logic.tasks.descendantsOf
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime

data class TasksUiState(
    val isLoading: Boolean = true,
    val spaces: List<Space> = emptyList(),
    /** The space shown, or null for all. */
    val space: Space? = null,
    /** The projects of the space shown. */
    val projects: List<Project> = emptyList(),
    /** The filters as they apply here (a project or a person no longer here counts as any). */
    val filters: TaskFilters = TaskFilters(),
    /** The tasks of the space shown that pass the filters, in list order. */
    val visible: List<Task> = emptyList(),
    /** Every task, for parents and progress. */
    val tasks: List<Task> = emptyList(),
    val projectNames: Map<ProjectId, String> = emptyMap(),
    /** The key of each project's icon ([com.gabriele.pallino.data.Project.icon]), as [projectNames] its name. */
    val projectIcons: Map<ProjectId, String> = emptyMap(),
    val noteTitles: Map<NoteId, String> = emptyMap(),
    val today: LocalDate = LocalDate.now(),
    /** The time it is, to the minute: a task whose day and time have come is in progress. */
    val now: LocalDateTime = today.atStartOfDay(),
    val swipeLeft: SwipeAction = SwipeAction.Snooze,
    /** The user's initials, for the tasks assigned to them. */
    val initials: String = "",
    val navigation: NavigationPreferences = NavigationPreferences(),
    /** Labs: the dots of the spaces at the right edge. */
    val spaceDots: Boolean = false,
)

sealed interface TasksAction {
    /** A space picked on the dots (Labs), shown in every overview. */
    data class SpacePicked(val space: SpaceId) : TasksAction
    data class FiltersChanged(val filters: TaskFilters) : TasksAction
    /** Ticks or unticks a task (alone: its subtasks stay as they are). */
    data class Toggled(val id: TaskId) : TasksAction
    /** Ticks a task and everything below it. */
    data class TreeCompleted(val id: TaskId) : TasksAction
    data class Snoozed(val id: TaskId) : TasksAction
    data class RemindLater(val id: TaskId) : TasksAction
    data class DatePicked(val id: TaskId, val date: LocalDate, val isDay: Boolean) : TasksAction
    /** Starts a task by hand, or puts one started by hand back to do. */
    data class StartToggled(val id: TaskId) : TasksAction
}

/** Tasks: the space every overview shows and the filters left last, the tasks they show, and what can be done to them from the list. */
class TasksViewModel(
    private val tasks: TaskRepository,
    notes: NoteRepository,
    spaces: SpaceRepository,
    projects: ProjectRepository,
    private val settings: SettingsRepository,
    today: TodayRepository,
    private val commands: TaskCommands,
) : ViewModel() {
    private val base = combine(
        tasks.observeTasks(), spaces.observeSpaces(), projects.observeProjects(), today.observeToday(), today.observeNow(), ::Base,
    )

    val uiState: StateFlow<TasksUiState> = combine(base, settings.observeTasksPreferences(), notes.observeNotes()) { b, prefs, noteList ->
        state(b, prefs, noteList.associate { it.id to it.title })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TasksUiState())

    private data class Base(val tasks: List<Task>, val spaces: List<Space>, val projects: List<Project>, val today: LocalDate, val now: LocalDateTime)

    private fun state(b: Base, prefs: TasksPreferences, noteTitles: Map<NoteId, String>): TasksUiState {
        val space = b.spaces.firstOrNull { it.id == prefs.space }
        val scope = space?.id
        val spaceProjects = if (scope != null) b.projects.filter { it.space == scope } else emptyList()
        val filters = prefs.filters.keeping(spaceProjects.map { it.id.value }, space?.people.orEmpty().map { it.name })
        return TasksUiState(
            isLoading = false, spaces = b.spaces, space = space, projects = spaceProjects,
            filters = filters, visible = b.tasks.filter { (scope == null || it.space == scope) && filters.matches(it, b.today, b.now) },
            tasks = b.tasks, projectNames = b.projects.associate { it.id to it.name },
            projectIcons = b.projects.associate { it.id to it.icon }, noteTitles = noteTitles, today = b.today, now = b.now,
            swipeLeft = prefs.swipeLeft, initials = prefs.initials, navigation = prefs.navigation, spaceDots = prefs.spaceDots,
        )
    }

    fun onAction(action: TasksAction) {
        val s = uiState.value
        fun task(id: TaskId) = s.tasks.firstOrNull { it.id == id }
        viewModelScope.launch {
            when (action) {
                is TasksAction.SpacePicked -> settings.showSpace(action.space)
                is TasksAction.FiltersChanged -> settings.setTaskFilters(action.filters)
                is TasksAction.Toggled -> task(action.id)?.let { t ->
                    commands.tick(t, s.tasks, listOf(t.id), s.filters.hideDone, s.today) { tasks.toggle(t.id) }
                }
                is TasksAction.TreeCompleted -> task(action.id)?.let { t ->
                    val open = (s.tasks.descendantsOf(t.id) + t).filter { !it.done }.map { it.id }
                    commands.tick(t, s.tasks, open, s.filters.hideDone, s.today) { tasks.completeTree(t.id) }
                }
                is TasksAction.Snoozed -> task(action.id)?.let { commands.snooze(it, s.today) }
                is TasksAction.RemindLater -> task(action.id)?.let { commands.remindLater(it) }
                is TasksAction.DatePicked -> task(action.id)?.let { commands.setDate(it, action.date, action.isDay, s.today) }
                is TasksAction.StartToggled -> task(action.id)?.let { commands.toggleStarted(it, s.now) }
            }
        }
    }

    companion object {
        fun factory(container: AppContainer) = viewModelFactory {
            initializer {
                TasksViewModel(
                    container.tasks, container.notes, container.spaces, container.projects, container.settings, container.today,
                    TaskCommands(container.tasks, container.messages, container.clock, container.celebrations),
                )
            }
        }
    }
}
