package com.gabriele.pallino.logic.focus

import com.gabriele.pallino.data.Task
import com.gabriele.pallino.logic.daysFrom
import com.gabriele.pallino.logic.timeOf
import java.time.Duration
import java.time.LocalDateTime

/** How Pallino feels on Focus about the tasks there. */
enum class Mood { Happy, Calm, Worried, Sad }

/**
 * Pallino's mood and what it comes from: [overdue] tasks (their day or deadline passed), [close] deadlines (within
 * [CLOSE_DAYS] days), the [nearest] of those, and [open], every task still to do.
 */
data class PallinoMood(
    val mood: Mood = Mood.Calm,
    val open: Int = 0,
    val overdue: Int = 0,
    val close: Int = 0,
    val nearest: Task? = null,
    /** A task was done a moment ago ([HAPPY_FOR]): the happiness is for that, not for an empty list. */
    val justDone: Boolean = false,
)

/** Overdue tasks from this many on make Pallino sad; fewer only worry it. */
const val SAD_FROM = 3

/** A deadline within this many days (today included) worries Pallino. */
const val CLOSE_DAYS = 2L

/** How long a task done keeps Pallino happy, whatever else is waiting. */
val HAPPY_FOR: Duration = Duration.ofMinutes(10)

/**
 * Pallino's mood over the [open] tasks Focus shows, at [now]: happy for a while after a task is done ([lastDone]) and
 * when nothing is left; sad with [SAD_FROM] overdue tasks or more; worried by a deadline coming close or a task or
 * two overdue; calm otherwise.
 */
fun pallinoMood(open: List<Task>, now: LocalDateTime, lastDone: LocalDateTime? = null): PallinoMood {
    val today = now.toLocalDate()
    val todo = open.filter { !it.done }
    fun deadlinePassed(t: Task): Boolean {
        val d = t.deadline ?: return false
        val days = daysFrom(today, d)
        return days < 0 || (days == 0 && timeOf(t.deadlineTime)?.isBefore(now.toLocalTime()) == true)
    }
    val overdue = todo.count { t -> t.day?.isBefore(today) == true || deadlinePassed(t) }
    val close = todo.filter { t -> t.deadline?.let { !deadlinePassed(t) && daysFrom(today, it) <= CLOSE_DAYS } == true }
        .sortedWith(compareBy<Task>({ it.deadline }, { timeOf(it.deadlineTime) }))
    // a moment ago, or a moment from now when the minute shown is behind the tick
    val justDone = lastDone != null && Duration.between(lastDone, now) < HAPPY_FOR
    val mood = when {
        justDone -> Mood.Happy
        todo.isEmpty() -> Mood.Happy
        overdue >= SAD_FROM -> Mood.Sad
        overdue > 0 || close.isNotEmpty() -> Mood.Worried
        else -> Mood.Calm
    }
    return PallinoMood(mood, todo.size, overdue, close.size, close.firstOrNull(), justDone)
}
