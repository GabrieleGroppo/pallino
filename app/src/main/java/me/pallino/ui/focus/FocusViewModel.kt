package me.pallino.ui.focus

import me.pallino.data.ProjectId
import me.pallino.logic.tasks.ObserveOthersTasks
import me.pallino.logic.tasks.OthersTasks
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import me.pallino.AppContainer
import me.pallino.data.Project
import me.pallino.data.Space
import me.pallino.data.Task
import me.pallino.data.TaskId
import me.pallino.data.projects.ProjectRepository
import me.pallino.data.spaces.SpaceRepository
import me.pallino.data.tasks.TaskRepository
import me.pallino.data.time.TodayRepository
import me.pallino.data.trash.TrashRepository
import me.pallino.logic.FocusContext
import me.pallino.logic.Ranked
import me.pallino.logic.focusContextOf
import me.pallino.logic.rankAll
import me.pallino.logic.focus.PallinoMood
import me.pallino.logic.focus.pallinoMood
import me.pallino.logic.tasks.descendantsOf
import me.pallino.ui.common.Celebrations
import me.pallino.ui.common.Messages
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
    /** The open tasks you can do, most important first. */
    val ranked: List<Ranked> = emptyList(),
    /** Those due today or overdue, for the review. */
    val todayQueue: List<Ranked> = emptyList(),
    val projectNames: Map<ProjectId, String> = emptyMap(),
    /** Every task, to follow the review's cards as they change. */
    val tasks: List<Task> = emptyList(),
    val context: FocusContext = FocusContext(),
    val today: LocalDate = LocalDate.now(),
    /** How Pallino feels about the tasks shown. */
    val pallino: PallinoMood = PallinoMood(),
)

sealed interface FocusAction {
    /** Ticks a task from the list, with Undo. */
    data class Toggled(val id: TaskId) : FocusAction
}

/** Focus: the open tasks of every space ranked, and the review of today's. */
class FocusViewModel(
    private val tasks: TaskRepository,
    spaces: SpaceRepository,
    projects: ProjectRepository,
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
        lists, othersTasks?.invoke() ?: flowOf(OthersTasks()), celebrations?.lastDone ?: flowOf(null),
    ) { l, others, lastDone ->
        val ranked = rankAll(l.tasks.filterNot(others::hides), l.context)
        FocusUiState(
            isLoading = false, projectNames = l.projects.associate { it.id to it.name }, spaces = l.spaces, ranked = ranked,
            todayQueue = ranked.filter { r -> r.task.day?.let { !it.isAfter(l.today) } == true }, tasks = l.tasks,
            context = l.context, today = l.today,
            pallino = pallinoMood(ranked.map { it.task }, l.context.now, lastDone),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FocusUiState())

    fun onAction(action: FocusAction) {
        val s = uiState.value
        viewModelScope.launch {
            when (action) {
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
                    container.tasks, container.spaces, container.projects, container.today,
                    container.trash, container.messages, container.observeOthersTasks, container.celebrations,
                )
            }
        }
    }
}
