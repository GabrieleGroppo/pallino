package me.pallino.logic.pool

import me.pallino.data.ME
import me.pallino.data.Reminder
import me.pallino.data.SpaceId
import me.pallino.data.Task
import me.pallino.logic.dayOffset
import me.pallino.logic.parseRecurrence
import me.pallino.logic.prioMarks
import me.pallino.logic.projectSlug
import me.pallino.logic.reminderTyped
import me.pallino.logic.tasks.durationToken
import me.pallino.logic.timeOf
import me.pallino.logic.timeWordFor
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val DAY_WORD = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

/** The word for [day] a person would write: "today", "friday" within the week, "5 Jan", "5 Jan 2028" when that isn't the next one. */
fun plainDayWord(day: LocalDate, today: LocalDate): String {
    if (day == today) return "today"
    if (day == today.plusDays(1)) return "tomorrow"
    if (day > today && day < today.plusDays(7)) return day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH).lowercase()
    val next = today.plusDays(dayOffset("${day.dayOfMonth}/${day.monthValue}", today).toLong())
    return day.format(DAY_WORD) + if (next == day) "" else " ${day.year}"
}

/**
 * [task] as the one line it could have been written in: "Book the table saturday 20:00 !! #dinner @Luca". What a line
 * can't say (a description, a deadline's own time…) isn't in it, and [changed] leaves it as it is.
 */
fun lineOf(task: Task, project: String?, mention: String?, today: LocalDate): String = buildList {
    add(task.title)
    task.recurrence?.let { r -> r.label.lowercase().takeIf { parseRecurrence(it)?.rule?.label == r.label }?.let(::add) }
    task.day?.let { add(plainDayWord(it, today)) }
    timeOf(task.time)?.let { add(timeWordFor(it)) }
    task.duration?.let { add("~" + durationToken(it)) }
    prioMarks(task.prio).takeIf { it.isNotEmpty() }?.let(::add)
    project?.let { add("#" + projectSlug(it)) }
    if (task.who.isNotEmpty() && task.who != ME && mention != null) add("@$mention")
    // last: a time after it would be its own
    task.deadline?.let { add("by " + plainDayWord(it, today) + (timeOf(task.deadlineTime)?.let { t -> " " + timeWordFor(t) } ?: "")) }
}.joinToString(" ")

/**
 * [lineOf] with the place and the reminders as well, for a task that has no page of its own yet to change them on. What
 * would be read as something else ("at 7 Gold Street") isn't in it, and [changed] leaves it as it is.
 */
fun wholeLineOf(task: Task, project: String?, mention: String?, now: LocalDateTime, read: (String) -> PoolLine): PoolLine {
    val line = read(lineOf(task, project, mention, now.toLocalDate()))
    val words = task.reminders.mapNotNull { reminderWord(it, now) }
    val reminded = if (words.isEmpty() || words.size < task.reminders.size) line else read(line.put(reminder = words.joinToString(" ;")))
    if (task.location.isEmpty()) return reminded
    val placed = read(reminded.put(place = task.location))
    fun PoolLine.says() = task(SpaceId("")).let { listOf(it.title, it.day, it.time, it.deadline, it.deadlineTime, it.reminders, name, who) }
    return if (placed.task(SpaceId("")).location.equals(task.location, ignoreCase = true) && placed.says() == reminded.says()) placed else reminded
}

/** What to write after ";" for [reminder]: "30m", "tomorrow 9:00"; null when it can't be said there. */
private fun reminderWord(reminder: Reminder, now: LocalDateTime): String? = when (reminder) {
    is Reminder.Before -> reminder.minutes.let { m -> if (m > 0 && m % DAY == 0) "${m / DAY}d" else if (m > 0 && m % 60 == 0) "${m / 60}h" else "${m}m" }
    is Reminder.At -> plainDayWord(reminder.time.toLocalDate(), now.toLocalDate()) + " " + timeWordFor(reminder.time.toLocalTime())
}.takeIf { reminderTyped(it, now) == reminder }

private const val DAY = 24 * 60

/**
 * [this] with what changed in its line, from [before] to [after]: only what reads differently is touched, so whatever
 * the line didn't say, or said in its own way, stays. The project and the person are looked up by who asks.
 */
fun Task.changed(before: PoolLine, after: PoolLine): Task {
    val a = before.task(space)
    val b = after.task(space)
    fun <T> pick(of: (Task) -> T, mine: T): T = if (of(a) == of(b)) mine else of(b)
    return copy(
        title = if (b.title.isBlank()) title else pick(Task::title, title),
        day = pick(Task::day, day), time = pick(Task::time, time),
        deadline = pick(Task::deadline, deadline), deadlineTime = pick(Task::deadlineTime, deadlineTime),
        prio = pick(Task::prio, prio), duration = pick(Task::duration, duration), location = pick(Task::location, location),
        recurrence = pick(Task::recurrence, recurrence), reminders = pick(Task::reminders, reminders),
    )
}
