package me.pallino.logic.timeline

import me.pallino.data.ProjectId
import me.pallino.data.SpaceId
import me.pallino.data.Task
import me.pallino.data.calendar.CalendarEvent
import me.pallino.logic.NO_PROJECT
import me.pallino.logic.timeOf
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Free time shorter than this between two tasks gets no line of its own. */
const val MIN_FREE_MINUTES = 15

/**
 * What there is to do on [day]. Timed tasks outside the selection ([TimelineItem.Block.elsewhere]) stay
 * visible alongside the plan, as do the events from the phone's calendars.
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

    /** Nothing to do, even when there are blocks outside the selection. */
    val isEmpty: Boolean get() = tasks.isEmpty()
}

/** A space's Inbox ([NO_PROJECT]) contains the tasks without a project. No space means all spaces; [among], these projects only, of any space. */
private fun Task.inPlan(space: SpaceId?, project: String?, among: Set<ProjectId>?) =
    (space == null || (this.space == space && (project == null || (projectId?.value ?: NO_PROJECT) == project))) && (among == null || projectId in among)

/** Open tasks for the calendar dots, including today's overdue tasks and deadlines as in [planDay]. */
fun openByDay(tasks: List<Task>, now: LocalDateTime, space: SpaceId? = null, project: String? = null, among: Set<ProjectId>? = null): Map<LocalDate, Int> {
    val today = now.toLocalDate()
    val open = tasks.filter { !it.done && it.day != null && it.inPlan(space, project, among) }.groupingBy { it.day!! }.eachCount().toMutableMap()
    planDay(tasks, today, now, space, project = project, among = among).open.let { if (it > 0) open[today] = it else open.remove(today) }
    return open
}

/**
 * The plan of [day] out of [tasks] and the [events] of the phone's calendars, as it looks at [now], for [space]
 * (null: all spaces) and its [project] (null: the whole space, [NO_PROJECT]: Inbox), or for the projects [among] all.
 *
 * - The timeline has the tasks of that day with a time, the earliest first (the same time keeps their order), each
 *   for its duration; between two of them, the free time of [MIN_FREE_MINUTES] or more; on today, where the time it is
 *   falls. A task that starts before the one above has ended overlaps it. Timed tasks outside the selection stay
 *   on the line as [TimelineItem.Block.elsewhere] so filtering never makes busy time look free.
 * - The events of that day are on the timeline too, in every space: their time is taken, and a task that starts during
 *   one overlaps it. At the same time, the event comes first. The part of the event in the day is what counts: one that
 *   began the day before starts at midnight. Those that take the whole day (all-day ones, or one that began before
 *   it and ends after it) are in [DayPlan.allDay] instead.
 * - Anytime has the tasks of that day without a time. On today also the open tasks left on an earlier day (overdue)
 *   and those with no day whose deadline is today or has passed: they are to be done today too. The overdue ones come
 *   first, then those with a deadline, then the day's own, the most important first; done ones at the bottom.
 */
fun planDay(
    tasks: List<Task>, day: LocalDate, now: LocalDateTime, space: SpaceId? = null,
    events: List<CalendarEvent> = emptyList(), project: String? = null, among: Set<ProjectId>? = null,
): DayPlan {
    val today = now.toLocalDate()
    val isToday = day == today
    val timed = mutableListOf<Pair<Task, LocalTime>>()
    val anytime = mutableListOf<Task>()
    for (t in tasks) {
        val d = t.day
        val time = if (d == day) timeOf(t.time) else null
        when {
            time != null -> timed += t to time
            !t.inPlan(space, project, among) -> Unit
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
        TimelineItem.Block(t, start, t.duration?.toMinutes()?.toInt()?.takeIf { it > 0 }, elsewhere = !t.inPlan(space, project, among))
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
    // A block outside the selection can run into a selected task or calendar event in either direction.
    // Keep the latest end behind it and the very next start ahead of it, even across several outside blocks.
    val selected = timed.filterNot { it is TimelineItem.Block && it.elsewhere }
    var next = 0
    var selectedEnd = -1
    for ((index, b) in timed.withIndex()) {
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
        if (b is TimelineItem.Block && b.elsewhere) {
            val ahead = selected.getOrNull(next)
            val clashes = b.startMinute < selectedEnd || (ahead != null && ahead.startMinute < b.conflictEnd)
            items += b.copy(overlaps = clashes)
        } else {
            next++
            selectedEnd = maxOf(selectedEnd, b.conflictEnd)
            items += when (b) {
                is TimelineItem.Block -> b.copy(overlaps = (from != null && b.startMinute < from) || timed.getOrNull(index - 1)?.start == b.start)
                is TimelineItem.Event -> b
            }
        }
        cursor = maxOf(from ?: 0, b.endMinute)
    }
    // after the last task, once it is over
    if (!nowPlaced && cursor != null && nowMinute!! >= cursor) items += TimelineItem.Now(now!!)
    return items
}

/** Even a moment can clash with another start at the same minute. It adds no time to the plan or the free slots. */
private val TimelineItem.Timed.conflictEnd get() = maxOf(endMinute, startMinute + 1)

private fun clock(minute: Int): LocalTime = LocalTime.of(minute / 60, minute % 60)
