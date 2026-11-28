package com.gabriele.pallino.ui.tasks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.gabriele.pallino.AppContainer
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.Project
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.TaskId
import com.gabriele.pallino.data.notes.NoteRepository
import com.gabriele.pallino.data.places.PlaceRepository
import com.gabriele.pallino.data.projects.ProjectRepository
import com.gabriele.pallino.data.settings.SettingsRepository
import com.gabriele.pallino.data.spaces.SpaceRepository
import com.gabriele.pallino.data.tasks.TaskRepository
import com.gabriele.pallino.data.time.TodayRepository
import com.gabriele.pallino.data.trash.TrashRepository
import com.gabriele.pallino.logic.dayLabel
import com.gabriele.pallino.logic.tasks.descendantsOf
import com.gabriele.pallino.ui.common.Celebrations
import com.gabriele.pallino.ui.common.Messages
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime

data class TaskUiState(
    val isLoading: Boolean = true,
    /** null once loaded: the task isn't there (deleted). */
    val task: Task? = null,
    /** Every task, for its subtasks, parent and the candidates to attach. */
    val tasks: List<Task> = emptyList(),
    /** Every note, for the one it belongs to and the ones it could. */
    val notes: List<Note> = emptyList(),
    val spaces: List<Space> = emptyList(),
    val projects: List<Project> = emptyList(),
    val placeNames: List<String> = emptyList(),
    /** The reminder every task with a time gets, minutes before (null: none). */
    val reminderLead: Int? = 0,
    val today: LocalDate = LocalDate.now(),
    /** The time it is, to the minute: the task is in progress once its day and time have come. */
    val now: LocalDateTime = today.atStartOfDay(),
)

sealed interface TaskAction {
    /** Ticks the task, with everything below it when [all]. */
    data class Completed(val all: Boolean) : TaskAction
    data class SubtaskToggled(val id: TaskId) : TaskAction
    data object Tomorrow : TaskAction
    /** Starts the task by hand, or puts it back to do when it was started by hand. */
    data object StartToggled : TaskAction
    data class Saved(val task: Task) : TaskAction
    data object Detached : TaskAction
    data object NoteDetached : TaskAction
    data class NotePicked(val note: NoteId) : TaskAction
    /** Puts the task under [other] ([asParent]), or [other] under the task. */
    data class Nested(val other: TaskId, val asParent: Boolean) : TaskAction
    data object Deleted : TaskAction
    data object TreeDeleted : TaskAction
    data object DeletedKeepingSubtasks : TaskAction
}

/** One task's page, with a ViewModel of its own while it is open. Deleting leaves the page: it runs in the app's scope. */
class TaskViewModel(
    private val id: TaskId,
    private val tasks: TaskRepository,
    notes: NoteRepository,
    spaces: SpaceRepository,
    projects: ProjectRepository,
    places: PlaceRepository,
    settings: SettingsRepository,
    today: TodayRepository,
    private val trash: TrashRepository,
    private val messages: Messages,
    private val appScope: CoroutineScope,
    /** Confetti for a task done; none in tests that don't need it. */
    private val celebrations: Celebrations? = null,
) : ViewModel() {
    private val lists = combine(tasks.observeTasks(), notes.observeNotes(), spaces.observeSpaces(), projects.observeProjects(), places.observePlaces()) {
        taskList, noteList, spaceList, projectList, placeList -> TaskUiState(
            isLoading = false, task = taskList.firstOrNull { it.id == id }, tasks = taskList, notes = noteList, spaces = spaceList,
            projects = projectList, placeNames = placeList.map { it.name },
        )
    }

    private val commands = TaskCommands(tasks, messages, celebrations = celebrations)

    val uiState: StateFlow<TaskUiState> = combine(
        lists, settings.observeTasksPreferences().map { it.reminderLead }, today.observeToday(), today.observeNow(),
    ) { s, lead, day, now ->
        s.copy(reminderLead = lead, today = day, now = now)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TaskUiState())

    private suspend fun current(id: TaskId) = tasks.getTask(id)

    fun onAction(action: TaskAction) {
        val s = uiState.value
        val t = s.task ?: return
        when (action) {
            is TaskAction.Completed -> viewModelScope.launch {
                val before = listOf(t) + s.tasks.descendantsOf(t.id)
                if (action.all) tasks.completeTree(t.id) else tasks.toggle(t.id)
                if (!t.done) celebrations?.taskDone(t)
                if (!t.done && t.recurrence != null) messages.show("Done · Next: ${dayLabel(current(t.id)?.day, s.today)}", "Undo") { tasks.restore(before) }
            }
            is TaskAction.SubtaskToggled -> viewModelScope.launch {
                val sub = s.tasks.firstOrNull { it.id == action.id } ?: return@launch
                tasks.toggle(sub.id)
                if (!sub.done) celebrations?.taskDone(sub)
                if (!sub.done && sub.recurrence != null) messages.show("Done · Next: ${dayLabel(current(sub.id)?.day, s.today)}", "Undo") { tasks.restore(listOf(sub)) }
            }
            TaskAction.Tomorrow -> viewModelScope.launch {
                val next = maxOf(t.day ?: s.today, s.today).plusDays(1)
                tasks.update(t.copy(day = next))
                messages.show("Moved to " + dayLabel(next, s.today).lowercase())
            }
            TaskAction.StartToggled -> viewModelScope.launch { commands.toggleStarted(t, s.now) }
            is TaskAction.Saved -> viewModelScope.launch {
                tasks.update(action.task)
                messages.show("Task saved")
            }
            TaskAction.Detached -> viewModelScope.launch {
                tasks.setParent(t.id, null)
                messages.show("Now a task on its own")
            }
            TaskAction.NoteDetached -> viewModelScope.launch { tasks.attachToNote(t.id, null) }
            is TaskAction.NotePicked -> viewModelScope.launch {
                tasks.attachToNote(t.id, action.note)
                messages.show("Attached to “${s.notes.firstOrNull { it.id == action.note }?.title}”")
            }
            is TaskAction.Nested -> viewModelScope.launch {
                val ok = if (action.asParent) tasks.setParent(t.id, action.other) else tasks.setParent(action.other, t.id)
                messages.show(if (ok) (if (action.asParent) "Now a subtask" else "Subtask attached") else "Can't nest it: two levels only")
            }
            TaskAction.Deleted -> appScope.launch { deleted("Task deleted", tasks.delete(t.id)) }
            TaskAction.TreeDeleted -> appScope.launch { deleted("Deleted with its subtasks", tasks.deleteTree(t.id)) }
            TaskAction.DeletedKeepingSubtasks -> appScope.launch { deleted("Deleted; subtasks kept", tasks.deleteKeepingSubtasks(t.id)) }
        }
    }

    /** "[text]", with Undo when it went to the trash. */
    private fun deleted(text: String, entry: Long?) {
        if (entry == null) messages.show(text) else messages.show(text, "Undo") { if (trash.restore(entry)) messages.show("Put back") }
    }

    companion object {
        fun factory(container: AppContainer, id: TaskId) = viewModelFactory {
            initializer {
                TaskViewModel(
                    id, container.tasks, container.notes, container.spaces, container.projects, container.places, container.settings,
                    container.today, container.trash, container.messages, container.appScope, container.celebrations,
                )
            }
        }
    }
}
