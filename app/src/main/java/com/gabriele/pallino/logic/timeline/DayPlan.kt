package com.gabriele.pallino.logic.timeline

import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.calendar.CalendarEvent
import com.gabriele.pallino.logic.timeOf
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Free time shorter than this between two tasks gets no line of its own. */
const val MIN_FREE_MINUTES = 15

/**
 * What there is to do on [day], in a space or in all of them: [anytime], the tasks with no time, then the [timeline]
 * from the top of the day down. The blocks of other spaces are on the timeline too, to show the time they take, but
 * aren't part of the plan ([TimelineItem.Block.elsewhere]); so are the events of the phone's calendars, and those that
 * take the whole day are in [allDay].
 */
data class DayPlan(
    val day: LocalDate,
    val anytime: List<Task> = emptyList(),
    val timeline: List<TimelineItem> = emptyList(),
    val allDay: List<CalendarEvent> = emptyList(),
) {
    val blocks: List<TimelineItem.Block> get() = timeline.filterIsInstance<TimelineItem.Block>()

    /** The events of the calendars at their times. */
    val events: List<TimelineItem.Event> get() = timeline.filterIsInstance<TimelineItem.Event>()

    /** What is at a time, tasks and events. */
    val timed: List<TimelineItem.Timed> get() = timeline.filterIsInstance<TimelineItem.Timed>()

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
 * The plan of [day] out of [tasks] and the [events] of the phone's calendars, as it looks at [now], for [space] (null:
 * every space together).
 *
 * - The timeline has the tasks of that day with a time, the earliest first (the same time keeps their order), each
 *   for its duration; between two of them, the free time of [MIN_FREE_MINUTES] or more; on today, where the time it is
 *   falls. A task that starts before the one above has ended overlaps it. With a [space], the tasks of the others
 *   with a time that day are there too, as [TimelineItem.Block.elsewhere]: the time they take isn't free, so the free
 *   time is the same whatever the space. Two of them overlapping each other is no matter of this space.
 * - The events of that day are on the timeline too, in every space: their time is taken, and a task that starts during
 *   one overlaps it. At the same time, the event comes first. The part of the event in the day is what counts: one that
 *   began the day before starts at midnight. Those that take the whole day (all-day ones, or one that began before
 *   it and ends after it) are in [DayPlan.allDay] instead.
 * - Anytime has the tasks of that day without a time. On today also the open tasks left on an earlier day (overdue)
 *   and those with no day whose deadline is today or has passed: they are to be done today too. The overdue ones come
 *   first, then those with a deadline, then the day's own, the most important first; done ones at the bottom. With a
 *   [space], only its own.
 */
/**
 * How many open tasks each day has that has some, in [space] (null: all), as [planDay] counts them: a day's own, and
 * today's also what was left behind and what is due by today. The dots of the days to pick from.
 */
fun openByDay(tasks: List<Task>, now: LocalDateTime, space: SpaceId? = null): Map<LocalDate, Int> {
    val today = now.toLocalDate()
    val open = tasks.filter { !it.done && it.day != null && (space == null || it.space == space) }.groupingBy { it.day!! }.eachCount().toMutableMap()
    planDay(tasks, today, now, space).open.let { if (it > 0) open[today] = it else open.remove(today) }
    return open
}

fun planDay(tasks: List<Task>, day: LocalDate, now: LocalDateTime, space: SpaceId? = null, events: List<CalendarEvent> = emptyList()): DayPlan {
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
    val (allDay, atTimes) = eventsOf(events, day)
    // a stable sort: at the same time the event, then the tasks in their order
    val line = (atTimes + blocks).sortedBy { it.startMinute }
    return DayPlan(day, sortedAnytime, timeline(line, if (isToday) now.toLocalTime() else null), allDay)
}

/** The [events] of [day]: those that take all of it, and the others with the part of them in it. */
private fun eventsOf(events: List<CalendarEvent>, day: LocalDate): Pair<List<CalendarEvent>, List<TimelineItem.Event>> {
    val first = day.atStartOfDay()
    val last = day.plusDays(1).atStartOfDay()
    val allDay = mutableListOf<CalendarEvent>()
    val atTimes = mutableListOf<TimelineItem.Event>()
    for (e in events) {
        val moment = !e.end.isAfter(e.start)
        val inDay = if (moment) !e.start.isBefore(first) && e.start.isBefore(last) else e.end.isAfter(first) && e.start.isBefore(last)
        if (!inDay) continue
        val from = maxOf(e.start, first)
        val to = minOf(e.end, last)
        if (e.allDay || (from == first && to == last)) allDay += e
        else atTimes += TimelineItem.Event(e, from.toLocalTime(), if (moment) null else Duration.between(from, to).toMinutes().toInt())
    }
    return allDay.sortedBy { it.start } to atTimes.sortedBy { it.startMinute }
}

/** [timed] (by start) with the free time between them, overlaps marked, and [now] where it falls. */
private fun timeline(timed: List<TimelineItem.Timed>, now: LocalTime?): List<TimelineItem> {
    val items = mutableListOf<TimelineItem>()
    val nowMinute = now?.let { it.hour * 60 + it.minute }
    var nowPlaced = now == null
    // where the tasks and events above end: the latest end so far, since a long one can outlast the next…
    var cursor: Int? = null
    // …and the same for the tasks of the plan alone
    var planned: Int? = null
    for (b in timed) {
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
        when (b) {
            is TimelineItem.Block -> {
                val above = if (b.elsewhere) planned else from
                items += b.copy(overlaps = above != null && b.startMinute < above)
                if (!b.elsewhere) planned = maxOf(planned ?: 0, b.endMinute)
            }
            // an event overlapping a task is the task's matter: the task says it
            is TimelineItem.Event -> items += b
        }
        cursor = maxOf(from ?: 0, b.endMinute)
    }
    // after the last task, once it is over
    if (!nowPlaced && cursor != null && nowMinute!! >= cursor) items += TimelineItem.Now(now!!)
    return items
}

private fun clock(minute: Int): LocalTime = LocalTime.of(minute / 60, minute % 60)
