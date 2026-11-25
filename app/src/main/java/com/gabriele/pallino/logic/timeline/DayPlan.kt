package com.gabriele.pallino.logic.timeline

import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.logic.timeOf
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Free time shorter than this between two tasks gets no line of its own. */
const val MIN_FREE_MINUTES = 15

/**
 * What there is to do on [day], in a space or in all of them: [anytime], the tasks with no time, then the [timeline]
 * from the top of the day down. The blocks of other spaces are on the timeline too, to show the time they take, but
 * aren't part of the plan ([TimelineItem.Block.elsewhere]).
 */
data class DayPlan(
    val day: LocalDate,
    val anytime: List<Task> = emptyList(),
    val timeline: List<TimelineItem> = emptyList(),
) {
    val blocks: List<TimelineItem.Block> get() = timeline.filterIsInstance<TimelineItem.Block>()

    /** Every task of the plan, those with no time first. */
    val tasks: List<Task> get() = anytime + blocks.filterNot { it.elsewhere }.map { it.task }

    val open: Int get() = tasks.count { !it.done }
    val done: Int get() = tasks.count { it.done }

    /** The minutes of the tasks that say how long they take, done ones too: the day as it was planned. */
    val plannedMinutes: Int get() = tasks.sumOf { it.duration?.toMinutes()?.toInt() ?: 0 }

    /** Nothing to do, even when other spaces have blocks on the timeline. */
    val isEmpty: Boolean get() = tasks.isEmpty()
}

/**
 * The plan of [day] out of [tasks], as it looks at [now], for [space] (null: every space together).
 *
 * - The timeline has the tasks of that day with a time, the earliest first (the same time keeps their order), each
 *   for its duration; between two of them, the free time of [MIN_FREE_MINUTES] or more; on today, where the time it is
 *   falls. A task that starts before the one above has ended overlaps it. With a [space], the tasks of the others
 *   with a time that day are there too, as [TimelineItem.Block.elsewhere]: the time they take isn't free, so the free
 *   time is the same whatever the space. Two of them overlapping each other is no matter of this space.
 * - Anytime has the tasks of that day without a time. On today also the open tasks left on an earlier day (overdue)
 *   and those with no day whose deadline is today or has passed: they are to be done today too. The overdue ones come
 *   first, then those with a deadline, then the day's own, the most important first; done ones at the bottom. With a
 *   [space], only its own.
 */
fun planDay(tasks: List<Task>, day: LocalDate, now: LocalDateTime, space: SpaceId? = null): DayPlan {
    val today = now.toLocalDate()
    val isToday = day == today
    val timed = mutableListOf<Pair<Task, LocalTime>>()
    val anytime = mutableListOf<Task>()
    fun elsewhere(t: Task) = space != null && t.space != space
    for (t in tasks) {
        val d = t.day
        val time = if (d == day) timeOf(t.time) else null
        when {
            time != null -> timed += t to time
            elsewhere(t) -> Unit
            d == day -> anytime += t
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
        TimelineItem.Block(t, start, t.duration?.toMinutes()?.toInt()?.takeIf { it > 0 }, elsewhere = elsewhere(t))
    }
    return DayPlan(day, sortedAnytime, timeline(blocks, if (isToday) now.toLocalTime() else null))
}

/** [blocks] (by start) with the free time between them, overlaps marked, and [now] where it falls. */
private fun timeline(blocks: List<TimelineItem.Block>, now: LocalTime?): List<TimelineItem> {
    val items = mutableListOf<TimelineItem>()
    val nowMinute = now?.let { it.hour * 60 + it.minute }
    var nowPlaced = now == null
    // where the tasks above end: the latest end so far, since a long one can outlast the next…
    var cursor: Int? = null
    // …and the same for those of the plan alone
    var planned: Int? = null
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
        val above = if (b.elsewhere) planned else from
        items += b.copy(overlaps = above != null && b.startMinute < above)
        cursor = maxOf(from ?: 0, b.endMinute)
        if (!b.elsewhere) planned = maxOf(planned ?: 0, b.endMinute)
    }
    // after the last task, once it is over
    if (!nowPlaced && cursor != null && nowMinute!! >= cursor) items += TimelineItem.Now(now!!)
    return items
}

private fun clock(minute: Int): LocalTime = LocalTime.of(minute / 60, minute % 60)
