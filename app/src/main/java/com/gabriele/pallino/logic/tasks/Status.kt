package com.gabriele.pallino.logic.tasks

import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.tasks.TaskStatus
import com.gabriele.pallino.logic.timeOf
import java.time.LocalDateTime

/** When a task starts: its day at its time. null without a day or without a time (those start only by hand). */
fun Task.startsAt(): LocalDateTime? = day?.let { d -> timeOf(time)?.let(d::atTime) }

/**
 * The task's status at [now]: done; in progress when it was started by hand or its day and time have come (until it
 * is done, snoozed or moved later); otherwise to do.
 */
fun Task.statusAt(now: LocalDateTime): TaskStatus = when {
    done -> TaskStatus.Done
    started || startsAt()?.isAfter(now) == false -> TaskStatus.InProgress
    else -> TaskStatus.Todo
}

/** Whether only its time keeps it in progress: started on its own, so going back to do means moving it. */
fun Task.startedOnItsOwn(now: LocalDateTime): Boolean = !done && !started && startsAt()?.isAfter(now) == false
