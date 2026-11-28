package com.gabriele.pallino.ui.tasks

import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.TaskId
import com.gabriele.pallino.data.tasks.TaskRepository
import com.gabriele.pallino.logic.dayLabel
import com.gabriele.pallino.logic.deadlineLabel
import com.gabriele.pallino.logic.tasks.descendantsOf
import com.gabriele.pallino.logic.tasks.startedOnItsOwn
import com.gabriele.pallino.ui.common.Celebrations
import com.gabriele.pallino.ui.common.Messages
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/**
 * What ticking, snoozing and rescheduling a task do wherever tasks are listed (Tasks, a task's page, Focus), with
 * their toasts and Undo. Used by those screens' ViewModels.
 */
class TaskCommands(
    private val tasks: TaskRepository,
    private val messages: Messages,
    private val clock: Clock = Clock.systemDefaultZone(),
    /** Confetti for a task done; none in tests that don't need it. */
    private val celebrations: Celebrations? = null,
) {
    private suspend fun current(id: TaskId) = tasks.getTask(id)

    /**
     * Ticks [task] (or unticks it) by running [tick]. When it leaves the list (completed tasks hidden, [hideDone]) or is
     * a habit, which moves to its next date, the toast has Undo, putting back [ids] and everything below [task].
     */
    suspend fun tick(task: Task, all: List<Task>, ids: List<TaskId>, hideDone: Boolean, today: LocalDate, tick: suspend () -> Unit) {
        val before = (ids + all.descendantsOf(task.id).map { it.id }).distinct().mapNotNull { id -> all.firstOrNull { it.id == id } }
        tick()
        if (!task.done) celebrations?.taskDone(task)
        if (!task.done && (hideDone || task.recurrence != null)) {
            val text = if (task.recurrence != null) "“${task.title}” done · Next: ${dayLabel(current(task.id)?.day, today)}" else "“${task.title}” done"
            messages.show(text, "Undo") { tasks.restore(before) }
        }
    }

    /** Tomorrow, or the day after its own; Undo puts it back. */
    suspend fun snooze(task: Task, today: LocalDate) {
        tasks.moveToTomorrow(task.id)
        messages.show("“${task.title}”: " + dayLabel(current(task.id)?.day, today).lowercase(), "Undo") { tasks.update(task) }
    }

    /**
     * Starts [task] by hand, or puts it back to do when it was started by hand; Undo goes back. One whose day and time
     * have come is in progress already: only moving it takes it back.
     */
    suspend fun toggleStarted(task: Task, now: LocalDateTime) {
        if (task.done) return
        if (task.startedOnItsOwn(now)) {
            messages.show("“${task.title}” is in progress since ${task.time}")
            return
        }
        tasks.setStarted(task.id, !task.started)
        messages.show(if (task.started) "“${task.title}”: to do" else "“${task.title}” in progress", "Undo") { tasks.setStarted(task.id, task.started) }
    }

    /** A reminder in an hour; Undo takes it away. */
    suspend fun remindLater(task: Task) {
        val at = LocalDateTime.now(clock).plusHours(1).truncatedTo(ChronoUnit.MINUTES)
        tasks.remindAgain(task.id, at)
        messages.show("Reminder at %d:%02d".format(at.hour, at.minute), "Undo") { tasks.update(task) }
    }

    /** A day picked on the calendar for the task ([isDay]) or its deadline (which keeps its time); Undo puts it back. */
    suspend fun setDate(task: Task, date: LocalDate, isDay: Boolean, today: LocalDate) {
        val before = current(task.id) ?: return
        val after = if (isDay) before.copy(day = date) else before.copy(deadline = date)
        tasks.update(after)
        messages.show(if (isDay) "“${task.title}”: " + dayLabel(date, today).lowercase() else "Deadline " + deadlineLabel(after), "Undo") { tasks.update(before) }
    }
}
