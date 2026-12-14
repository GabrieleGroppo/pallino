package com.gabriele.pallino.ui.focus

import com.gabriele.pallino.logic.tasks.ObserveOthersTasks
import com.gabriele.pallino.logic.tasks.OthersTasks
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.gabriele.pallino.AppContainer
import com.gabriele.pallino.data.NavigationPreferences
import com.gabriele.pallino.data.Project
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.TaskId
import com.gabriele.pallino.data.projects.ProjectRepository
import com.gabriele.pallino.data.settings.SettingsRepository
import com.gabriele.pallino.data.spaces.SpaceRepository
import com.gabriele.pallino.data.tasks.TaskRepository
import com.gabriele.pallino.data.time.TodayRepository
import com.gabriele.pallino.data.trash.TrashRepository
import com.gabriele.pallino.logic.FocusContext
import com.gabriele.pallino.logic.NO_PROJECT
import com.gabriele.pallino.logic.Ranked
import com.gabriele.pallino.logic.focusContextOf
import com.gabriele.pallino.logic.rankAll
import com.gabriele.pallino.logic.focus.PallinoMood
import com.gabriele.pallino.logic.focus.pallinoMood
import com.gabriele.pallino.logic.tasks.descendantsOf
import com.gabriele.pallino.ui.common.Celebrations
import com.gabriele.pallino.ui.common.Messages
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

/** What swiping a card in the review does. */
enum class Decision { Done, Snooze, Discard }

data class FocusUiState(
    val isLoading: Boolean = true,
    val spaces: List<Space> = emptyList(),
    /** The space every overview shows (null: all). */
    val space: Space? = null,
    val project: Project? = null,
    val inbox: Boolean = false,
    /** The open tasks you can do, most important first. */
    val ranked: List<Ranked> = emptyList(),
    /** Those due today or overdue, for the review. */
    val todayQueue: List<Ranked> = emptyList(),
    /** Every task, to follow the review's cards as they change. */
    val tasks: List<Task> = emptyList(),
    val context: FocusContext = FocusContext(),
    val today: LocalDate = LocalDate.now(),
    val navigation: NavigationPreferences = NavigationPreferences(),
    /** Labs: the dots of the spaces at the right edge. */
    val spaceDots: Boolean = false,
    /** How Pallino feels about the tasks shown. */
    val pallino: PallinoMood = PallinoMood(),
)

sealed interface FocusAction {
    /** A space picked on the dots (Labs), shown in every overview. */
    data class SpacePicked(val space: SpaceId) : FocusAction
    /** Ticks a task from the list, with Undo. */
    data class Toggled(val id: TaskId) : FocusAction
}

/** Focus: the open tasks ranked, and the review of today's. */
class FocusViewModel(
    private val tasks: TaskRepository,
    spaces: SpaceRepository,
    projects: ProjectRepository,
    private val settings: SettingsRepository,
    today: TodayRepository,
    private val trash: TrashRepository,
    private val messages: Messages,
    /** Which tasks of others are left out; without it, every one of them. */
    othersTasks: ObserveOthersTasks? = null,
    /** The celebrations of the tasks ticked here, and when the last one was done anywhere (Pallino's mood). */
    private val celebrations: Celebrations? = null,
) : ViewModel() {
    private val lists = combine(tasks.observeTasks(), spaces.observeSpaces(), projects.observeProjects(), today.observeToday(), today.observeNow()) {
        taskList, spaceList, projectList, day, now -> Lists(taskList, spaceList, projectList, focusContextOf(spaceList, projectList, now), day)
    }

    private data class Lists(
        val tasks: List<Task>, val spaces: List<Space>, val projects: List<Project>, val context: FocusContext, val today: LocalDate,
    )

    val uiState: StateFlow<FocusUiState> = combine(
        lists, settings.observeTasksPreferences(), othersTasks?.invoke() ?: flowOf(OthersTasks()), celebrations?.lastDone ?: flowOf(null),
    ) { l, prefs, others, lastDone ->
        val space = l.spaces.firstOrNull { it.id == prefs.space }
        val project = l.projects.firstOrNull { it.space == space?.id && it.id.value == prefs.filters.project }
        val inbox = space != null && prefs.filters.project == NO_PROJECT
        // Rank before narrowing to the project so an open subtask elsewhere still keeps its parent out.
        val open = rankAll(l.tasks.filter { (space == null || it.space == space.id) && !others.hides(it) }, l.context)
        val ranked = when {
            inbox -> open.filter { it.task.projectId == null }
            project != null -> open.filter { it.task.projectId == project.id }
            else -> open
        }
        FocusUiState(
            isLoading = false, spaces = l.spaces, space = space, project = project, inbox = inbox, ranked = ranked,
            todayQueue = ranked.filter { r -> r.task.day?.let { !it.isAfter(l.today) } == true }, tasks = l.tasks,
            context = l.context, today = l.today,
            navigation = prefs.navigation, spaceDots = prefs.spaceDots,
            pallino = pallinoMood(ranked.map { it.task }, l.context.now, lastDone),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FocusUiState())

    fun onAction(action: FocusAction) {
        val s = uiState.value
        viewModelScope.launch {
            when (action) {
                is FocusAction.SpacePicked -> settings.showSpace(action.space)
                is FocusAction.Toggled -> s.tasks.firstOrNull { it.id == action.id }?.let { t ->
                    val before = listOf(t) + s.tasks.descendantsOf(t.id)
                    tasks.toggle(t.id)
                    if (!t.done) celebrations?.taskDone(t)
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
            Decision.Done -> {
                tasks.complete(task.id)
                celebrations?.taskDone(task)
            }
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
                    container.tasks, container.spaces, container.projects, container.settings, container.today,
                    container.trash, container.messages, container.observeOthersTasks, container.celebrations,
                )
            }
        }
    }
}
