package com.gabriele.pallino.logic.timeline

import com.gabriele.pallino.data.Task
import com.gabriele.pallino.logic.timeOf
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Free time shorter than this between two tasks gets no line of its own. */
const val MIN_FREE_MINUTES = 15

/**
 * What there is to do on [day], every space together: [anytime], the tasks with no time, then the [timeline] from the
 * top of the day down.
 */
data class DayPlan(
    val day: LocalDate,
    val anytime: List<Task> = emptyList(),
    val timeline: List<TimelineItem> = emptyList(),
) {
    val blocks: List<TimelineItem.Block> get() = timeline.filterIsInstance<TimelineItem.Block>()

    /** Every task of the plan, those with no time first. */
    val tasks: List<Task> get() = anytime + blocks.map { it.task }

    val open: Int get() = tasks.count { !it.done }
    val done: Int get() = tasks.count { it.done }

    /** The minutes of the tasks that say how long they take, done ones too: the day as it was planned. */
    val plannedMinutes: Int get() = tasks.sumOf { it.duration?.toMinutes()?.toInt() ?: 0 }

    val isEmpty: Boolean get() = anytime.isEmpty() && blocks.isEmpty()
}

/**
 * The plan of [day] out of [tasks], whatever their space, as it looks at [now].
 *
 * - The timeline has the tasks of that day with a time, the earliest first (the same time keeps their order), each
 *   for its duration; between two of them, the free time of [MIN_FREE_MINUTES] or more; on today, where the time it is
 *   falls. A task that starts before the one above has ended overlaps it.
 * - Anytime has the tasks of that day without a time. On today also the open tasks left on an earlier day (overdue)
 *   and those with no day whose deadline is today or has passed: they are to be done today too. The overdue ones come
 *   first, then those with a deadline, then the day's own, the most important first; done ones at the bottom.
 */
fun planDay(tasks: List<Task>, day: LocalDate, now: LocalDateTime): DayPlan {
    val today = now.toLocalDate()
    val isToday = day == today
    val timed = mutableListOf<Pair<Task, LocalTime>>()
    val anytime = mutableListOf<Task>()
    for (t in tasks) {
        val d = t.day
        when {
            d == day -> timeOf(t.time)?.let { timed += t to it } ?: anytime.add(t)
            !isToday || t.done -> Unit
            d != null && d.isBefore(today) -> anytime += t
            d == null && t.deadline?.isAfter(today) == false -> anytime += t
        }
    }
    fun group(t: Task) = when {
        t.done -> 3
        t.day == null -> 1
        t.day.isBefore(day) -> 0
        else -> 2
    }
    val sortedAnytime = anytime.sortedWith(compareBy({ group(it) }, { it.prio }, { it.day }, { it.deadline }))
    val blocks = timed.sortedBy { it.second }.map { (t, start) ->
        TimelineItem.Block(t, start, t.duration?.toMinutes()?.toInt()?.takeIf { it > 0 })
    }
    return DayPlan(day, sortedAnytime, timeline(blocks, if (isToday) now.toLocalTime() else null))
}

/** [blocks] (by start) with the free time between them, overlaps marked, and [now] where it falls. */
private fun timeline(blocks: List<TimelineItem.Block>, now: LocalTime?): List<TimelineItem> {
    val items = mutableListOf<TimelineItem>()
    val nowMinute = now?.let { it.hour * 60 + it.minute }
    var nowPlaced = now == null
    // where the tasks above end: the latest end so far, since a long one can outlast the next
    var cursor: Int? = null
    for (b in blocks) {
        val from = cursor
        if (!nowPlaced && nowMinute!! < b.startMinute && (from == null || nowMinute >= from)) {
            // the time it is comes before this task, after the ones above: the free time left starts now
            items += TimelineItem.Now(now!!)
            if (b.startMinute - nowMinute >= MIN_FREE_MINUTES) items += TimelineItem.Free(now, b.start)
            nowPlaced = true
        } else {
            // now inside a task above: that task is in progress, it needs no line
            if (!nowPlaced && nowMinute!! < b.startMinute) nowPlaced = true
            if (from != null && b.startMinute - from >= MIN_FREE_MINUTES) items += TimelineItem.Free(clock(from), b.start)
        }
        items += b.copy(overlaps = from != null && b.startMinute < from)
        cursor = maxOf(from ?: 0, b.endMinute)
    }
    // after the last task, once it is over
    if (!nowPlaced && cursor != null && nowMinute!! >= cursor) items += TimelineItem.Now(now!!)
    return items
}

private fun clock(minute: Int): LocalTime = LocalTime.of(minute / 60, minute % 60)
