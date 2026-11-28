package com.gabriele.pallino.logic.timeline

import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.calendar.CalendarEvent
import java.time.LocalTime

/** A line of a day's timeline, from the top of the day down: a task or an event at its time, the free time after it, the time it is. */
sealed interface TimelineItem {
    /** What takes time on the line: a task at its time, or an event of a calendar. */
    sealed interface Timed : TimelineItem {
        val start: LocalTime

        /** How long it lasts; null when it has no duration: a moment, not a block. */
        val minutes: Int?

        /** Minutes of the day it starts at, and those it ends at (past midnight when it goes on to the next day). */
        val startMinute: Int get() = start.hour * 60 + start.minute
        val endMinute: Int get() = startMinute + (minutes ?: 0)

        /** When it ends, on the clock (null without a duration). */
        val end: LocalTime? get() = minutes?.let { start.plusMinutes(it.toLong()) }
    }

    /**
     * [task] at [start], for [minutes]. [overlaps] when it starts before the task or the event above has ended.
     * [elsewhere] when it is of another space than the one the plan is for: not part of the plan, but its time is taken
     * all the same.
     */
    data class Block(
        val task: Task,
        override val start: LocalTime,
        override val minutes: Int?,
        val overlaps: Boolean = false,
        val elsewhere: Boolean = false,
    ) : Timed

    /**
     * [event] of a calendar of the phone, on this day from [start] for [minutes]: nothing to do, but its time is taken.
     * One that began on an earlier day starts at midnight, one that goes on to the next day ends at midnight.
     */
    data class Event(
        val event: CalendarEvent,
        override val start: LocalTime,
        override val minutes: Int?,
    ) : Timed

    /** Nothing planned from [from] to [to]: the time between two tasks, or after the last one when it is now. */
    data class Free(val from: LocalTime, val to: LocalTime) : TimelineItem {
        val minutes: Int get() = (to.hour * 60 + to.minute) - (from.hour * 60 + from.minute)
    }

    /** The time it is, on today's timeline: between the task that has gone and the next one. */
    data class Now(val time: LocalTime) : TimelineItem
}
