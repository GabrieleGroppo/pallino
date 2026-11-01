package com.gabriele.pallino.ui.focus

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.gabriele.pallino.AppContainer
import com.gabriele.pallino.data.MeetingJob
import com.gabriele.pallino.data.NavigationPreferences
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.TaskId
import com.gabriele.pallino.data.meetings.MeetingRepository
import com.gabriele.pallino.data.projects.ProjectRepository
import com.gabriele.pallino.data.settings.SettingsRepository
import com.gabriele.pallino.data.spaces.SpaceRepository
import com.gabriele.pallino.data.tasks.TaskRepository
import com.gabriele.pallino.data.time.TodayRepository
import com.gabriele.pallino.data.trash.TrashRepository
import com.gabriele.pallino.logic.FocusContext
import com.gabriele.pallino.logic.Ranked
import com.gabriele.pallino.logic.focusContextOf
import com.gabriele.pallino.logic.rankAll
import com.gabriele.pallino.logic.tasks.descendantsOf
import com.gabriele.pallino.ui.common.Messages
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

/** What swiping a card in the review does. */
enum class Decision { Done, Snooze, Discard }

data class FocusUiState(
    val isLoading: Boolean = true,
    val spaces: List<Space> = emptyList(),
    /** With the shared navigation, the space every overview shows (null: all). */
    val space: Space? = null,
    val sharedNavigation: Boolean = false,
    /** The open tasks you can do, most important first. */
    val ranked: List<Ranked> = emptyList(),
    /** Those due today or overdue, for the review. */
    val todayQueue: List<Ranked> = emptyList(),
    /** Every task, to follow the review's cards as they change. */
    val tasks: List<Task> = emptyList(),
    val meetings: List<MeetingJob> = emptyList(),
    val context: FocusContext = FocusContext(),
    val today: LocalDate = LocalDate.now(),
    val navigation: NavigationPreferences = NavigationPreferences(),
)

sealed interface FocusAction {
    data class ScopePicked(val space: SpaceId?) : FocusAction
    /** Ticks a task from the list, with Undo. */
    data class Toggled(val id: TaskId) : FocusAction
}

/** Focus: the open tasks ranked, the review of today's, and the meetings coming back. */
class FocusViewModel(
    private val tasks: TaskRepository,
    spaces: SpaceRepository,
    projects: ProjectRepository,
    meetings: MeetingRepository,
    private val settings: SettingsRepository,
    today: TodayRepository,
    private val trash: TrashRepository,
    private val messages: Messages,
) : ViewModel() {
    private val lists = combine(tasks.observeTasks(), spaces.observeSpaces(), projects.observeProjects(), meetings.observeJobs(), today.observeToday()) {
        taskList, spaceList, projectList, jobs, day -> Lists(taskList, spaceList, focusContextOf(spaceList, projectList), jobs, day)
    }

    private data class Lists(val tasks: List<Task>, val spaces: List<Space>, val context: FocusContext, val jobs: List<MeetingJob>, val today: LocalDate)

    val uiState: StateFlow<FocusUiState> = combine(lists, settings.observeTasksPreferences()) { l, prefs ->
        // with the shared navigation Focus shows the space every overview does
        val space = if (prefs.sharedNavigation) l.spaces.firstOrNull { it.id == prefs.space } else null
        val ranked = rankAll(l.tasks.filter { space == null || it.space == space.id }, l.context)
        FocusUiState(
            isLoading = false, spaces = l.spaces, space = space, sharedNavigation = prefs.sharedNavigation, ranked = ranked,
            todayQueue = ranked.filter { r -> r.task.day?.let { !it.isAfter(l.today) } == true }, tasks = l.tasks,
            meetings = l.jobs.filter { space == null || it.space == space.id }, context = l.context, today = l.today,
            navigation = prefs.navigation,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FocusUiState())

    fun onAction(action: FocusAction) {
        val s = uiState.value
        viewModelScope.launch {
            when (action) {
                is FocusAction.ScopePicked -> settings.showTasksOf(action.space)
                is FocusAction.Toggled -> s.tasks.firstOrNull { it.id == action.id }?.let { t ->
                    val before = listOf(t) + s.tasks.descendantsOf(t.id)
                    tasks.toggle(t.id)
                    messages.show("“${t.title}” done", "Undo") { tasks.restore(before) }
                }
            }
        }
    }

    /** What a card of the review was: as it was before (with its subtasks), and its trash entry if it was discarded. */
    data class Undo(val decision: Decision, val before: List<Task>, val trashed: Long?)

    /** Done, tomorrow, or into the trash; returns what [undo] needs. */
    suspend fun decide(task: Task, decision: Decision): Undo {
        val s = uiState.value
        val before = listOf(task) + s.tasks.descendantsOf(task.id)
        var trashed: Long? = null
        when (decision) {
            Decision.Done -> tasks.complete(task.id)
            Decision.Snooze -> tasks.update(task.copy(day = maxOf(task.day ?: s.today, s.today).plusDays(1)))
            Decision.Discard -> trashed = tasks.delete(task.id)
        }
        return Undo(decision, before, trashed)
    }

    suspend fun undo(u: Undo) {
        if (u.decision == Decision.Discard) u.trashed?.let { trash.restore(it) } else tasks.restore(u.before)
        messages.show("Undone")
    }

    companion object {
        fun factory(container: AppContainer) = viewModelFactory {
            initializer {
                FocusViewModel(
                    container.tasks, container.spaces, container.projects, container.meetings, container.settings, container.today,
                    container.trash, container.messages,
                )
            }
        }
    }
}
