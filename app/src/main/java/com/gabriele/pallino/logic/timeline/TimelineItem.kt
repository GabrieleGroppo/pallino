package com.gabriele.pallino.logic.timeline

import com.gabriele.pallino.data.Task
import java.time.LocalTime

/** A line of a day's timeline, from the top of the day down: a task at its time, the free time after it, the time it is. */
sealed interface TimelineItem {
    /**
     * [task] at [start], for [minutes] (null when it has no duration: a moment, not a block). [overlaps] when it starts
     * before the task above has ended. [elsewhere] when it is of another space than the one the plan is for: not part of
     * the plan, but its time is taken all the same.
     */
    data class Block(
        val task: Task,
        val start: LocalTime,
        val minutes: Int?,
        val overlaps: Boolean = false,
        val elsewhere: Boolean = false,
    ) : TimelineItem {
        /** Minutes of the day it starts at, and those it ends at (past midnight when it goes on to the next day). */
        val startMinute: Int get() = start.hour * 60 + start.minute
        val endMinute: Int get() = startMinute + (minutes ?: 0)

        /** When it ends, on the clock (null without a duration). */
        val end: LocalTime? get() = minutes?.let { start.plusMinutes(it.toLong()) }
    }

    /** Nothing planned from [from] to [to]: the time between two tasks, or after the last one when it is now. */
    data class Free(val from: LocalTime, val to: LocalTime) : TimelineItem {
        val minutes: Int get() = (to.hour * 60 + to.minute) - (from.hour * 60 + from.minute)
    }

    /** The time it is, on today's timeline: between the task that has gone and the next one. */
    data class Now(val time: LocalTime) : TimelineItem
}
