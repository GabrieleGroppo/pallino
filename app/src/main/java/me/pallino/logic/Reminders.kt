package me.pallino.logic

import me.pallino.data.Reminder
import me.pallino.data.Task
import me.pallino.data.TaskId
import me.pallino.logic.add.REMINDER_RE
import me.pallino.logic.tasks.addCalendar
import me.pallino.logic.tasks.asReminder
import me.pallino.logic.tasks.localMinutes
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

private val REMINDER = Regex(REMINDER_RE)
private val REMINDER_AT_CURSOR = Regex("(?<!\\S);([\\p{L}\\p{N}:]*)$")

val MORNING: LocalTime = LocalTime.MIN.plusMinutes(me.pallino.logic.add.MORNING.toLong())
val DAY_PARTS: Map<String, LocalTime> = me.pallino.logic.add.DAY_PARTS.mapValues { LocalTime.MIN.plusMinutes(it.value.toLong()) }

fun parseReminder(expr: String, now: LocalDateTime = LocalDateTime.now()): Reminder? =
    me.pallino.logic.add.parseReminder(expr, now.localMinutes(), addCalendar)?.asReminder()

/**
 * "5:00 PM" (a task's time) → 17:00; null for what isn't a time. A label can hold minutes that don't exist, from a
 * backup or from before they were refused: this runs at every start, so it must not throw.
 */
fun timeOf(label: String): LocalTime? {
    val m = Regex("(\\d{1,2}):(\\d{2})\\s*(AM|PM)", RegexOption.IGNORE_CASE).matchEntire(label.trim()) ?: return null
    val h12 = m.groupValues[1].toInt() % 12
    val minute = m.groupValues[2].toInt()
    if (minute > 59) return null
    return LocalTime.of(if (m.groupValues[3].equals("PM", true)) h12 + 12 else h12, minute)
}

/** When a task is due: its day at its time, in the morning when it has no time; null when it has no day. */
fun taskMoment(t: Task): LocalDateTime? = t.day?.atTime(timeOf(t.time) ?: MORNING)

/** When [r] goes off for [t]; null for one that counts back from a task with no date. */
fun reminderTime(r: Reminder, t: Task): LocalDateTime? = when (r) {
    is Reminder.At -> r.time
    is Reminder.Before -> taskMoment(t)?.minusMinutes(r.minutes.toLong())
}

/** "10 min", "1 h 30 min", "2 days". */
fun durationLabel(minutes: Int) = me.pallino.logic.add.durationLabel(minutes)

/** "Tomorrow, 9:00 AM", "Fri 30 Oct, 6:00 PM", "30 min before", "At its time". */
fun reminderLabel(r: Reminder, today: LocalDate = LocalDate.now()): String = when (r) {
    is Reminder.At -> {
        val date = r.time.toLocalDate()
        (if (daysFrom(today, date) in 0..1) dayLabel(date, today) else dateLabel(date)) + ", " + formatTime("%d:%02d".format(r.time.hour, r.time.minute))
    }
    is Reminder.Before -> if (r.minutes == 0) "At its time" else durationLabel(r.minutes) + " before"
}

/** The reminder that [token], typed right after ";", already is as a whole (";22:0" isn't one yet), or null. */
fun reminderTyped(token: String, now: LocalDateTime = LocalDateTime.now()): Reminder? =
    REMINDER.matchEntire(";" + token.lowercase())?.let { parseReminder(it.groupValues[1], now) }

/** A reminder being typed after ";" right before the cursor: what follows ";" so far, or null. */
fun reminderTokenAtCursor(text: String, cursor: Int): String? =
    REMINDER_AT_CURSOR.find(text.substring(0, cursor.coerceIn(0, text.length)))?.groupValues?.get(1)

/**
 * What the bar above the keyboard offers after ";" (a label, and what to write), filtered by what is typed.
 * Counting back from the task only makes sense when it has a date or a time ([hasDate]).
 */
fun reminderSuggestions(typed: String, hasDate: Boolean, now: LocalTime = LocalTime.now()): List<Pair<String, String>> {
    val all = buildList {
        if (hasDate) {
            add("10 min before" to "10m")
            add("1 h before" to "1h")
            add("1 day before" to "1d")
        }
        if (now.isBefore(DAY_PARTS["evening"])) add("This evening" to "evening")
        add("Tomorrow morning" to "tomorrow morning")
        add("Tomorrow evening" to "tomorrow evening")
    }
    if (typed.isEmpty()) return all
    return all.filter { (label, token) -> token.startsWith(typed, true) || label.split(' ').any { it.startsWith(typed, true) } }
}

/** What an alarm is for. */
enum class AlarmKind { Reminder, Morning, Evening }

/** Something to go off: a task's reminder ([taskId]), or a summary. */
data class Alarm(val taskId: TaskId?, val at: LocalDateTime, val kind: AlarmKind = AlarmKind.Reminder)

/**
 * Every reminder of the open tasks that are yours ([isYours]), in time order: the ones set on each task, and for a task
 * with a day and a time the one [lead] minutes before it (null: none). To the minute; the same minute twice for a task
 * counts once. With [morningAt] and [eveningAt], the summaries of today and of tomorrow too, so one of each is always
 * still to come.
 */
fun alarms(tasks: List<Task>, today: LocalDate, lead: Int?, morningAt: LocalTime? = null, eveningAt: LocalTime? = null): List<Alarm> {
    val reminders = tasks.filter { !it.done && it.isYours }.flatMap { t ->
        val atItsTime = if (lead != null && t.time.isNotEmpty()) listOf(Reminder.Before(lead)) else emptyList()
        (t.reminders + atItsTime).mapNotNull { reminderTime(it, t)?.truncatedTo(ChronoUnit.MINUTES) }.distinct().map { Alarm(t.id, it) }
    }
    fun summaries(at: LocalTime?, kind: AlarmKind) =
        at?.let { listOf(Alarm(null, today.atTime(it), kind), Alarm(null, today.plusDays(1).atTime(it), kind)) }.orEmpty()
    return (reminders + summaries(morningAt, AlarmKind.Morning) + summaries(eveningAt, AlarmKind.Evening)).sortedBy { it.at }
}

/** Deadlines by day, then by time; one without a time is due by the end of its day. */
private val byDeadline = compareBy<Task>({ it.deadline }, { timeOf(it.deadlineTime) ?: LocalTime.MAX })

/** "Deadline today 5:00 PM · Renew passport", for a summary (deadlines of today and tomorrow). */
private fun deadlineLine(t: Task, today: LocalDate) =
    "Deadline " + (if (t.deadline == today) "today" else "tomorrow") + (if (t.deadlineTime.isEmpty()) "" else " ${t.deadlineTime}") + " · " + t.title

/** The morning summary: a title, and a line per thing. */
data class Summary(val title: String, val text: String, val lines: List<String>)

/**
 * What the morning summary says: today's open tasks of yours (by time), the overdue ones, and the deadlines of today and
 * tomorrow. On a day with none of them it says so: once it's on, it always comes.
 */
fun morningSummary(tasks: List<Task>, day: LocalDate): Summary {
    val open = tasks.filter { !it.done && it.isYours }
    val today = open.filter { it.day == day }.sortedBy { timeOf(it.time) ?: LocalTime.MAX }
    val overdue = open.filter { it.isOverdue(day) }
    val deadlines = open.filter { it.deadline == day || it.deadline == day.plusDays(1) }.sortedWith(byDeadline)
    if (today.isEmpty() && overdue.isEmpty() && deadlines.isEmpty()) {
        return Summary("Nothing planned for today", "Nothing overdue, and no deadlines today or tomorrow.", emptyList())
    }
    val title = if (today.isEmpty()) "Nothing planned for today" else "Today: ${today.size} " + if (today.size == 1) "task" else "tasks"
    val text = listOfNotNull(
        overdue.size.takeIf { it > 0 }?.let { "$it overdue" },
        deadlines.size.takeIf { it > 0 }?.let { "$it " + if (it == 1) "deadline" else "deadlines" },
    ).joinToString(" · ").ifEmpty { today.joinToString(", ") { it.title } }
    val lines = today.map { t -> if (t.time.isEmpty()) t.title else "${t.time} · ${t.title}" } +
        deadlines.map { deadlineLine(it, day) } +
        overdue.map { "Overdue · " + it.title }
    return Summary(title, text, if (lines.size > 7) lines.take(6) + "and ${lines.size - 6} more" else lines)
}

/**
 * What the evening summary says, of your tasks: what is still open today and overdue, tomorrow's (by time), and
 * tomorrow's deadlines; on an evening with none of them, that it's all clear. Like the morning one, it always comes.
 */
fun eveningSummary(tasks: List<Task>, today: LocalDate): Summary {
    val open = tasks.filter { !it.done && it.isYours }
    val left = open.filter { it.day == today }
    val overdue = open.filter { it.isOverdue(today) }
    val tomorrow = open.filter { it.day == today.plusDays(1) }.sortedBy { timeOf(it.time) ?: LocalTime.MAX }
    val deadlines = open.filter { it.deadline == today.plusDays(1) }.sortedWith(byDeadline)
    fun tasks(n: Int) = "$n " + if (n == 1) "task" else "tasks"
    val title = when {
        left.isNotEmpty() -> "Still open today: ${tasks(left.size)}"
        tomorrow.isNotEmpty() -> "Tomorrow: ${tasks(tomorrow.size)}"
        else -> "Nothing left for today"
    }
    val text = listOfNotNull(
        tomorrow.size.takeIf { it > 0 && left.isNotEmpty() }?.let { "${tasks(it)} tomorrow" },
        overdue.size.takeIf { it > 0 }?.let { "$it overdue" },
        deadlines.size.takeIf { it > 0 }?.let { "$it " + (if (it == 1) "deadline" else "deadlines") + " tomorrow" },
    ).joinToString(" · ").ifEmpty { if (tomorrow.isEmpty() && left.isEmpty()) "Nothing planned for tomorrow either." else tomorrow.joinToString(", ") { it.title } }
    val lines = left.map { "Today · " + it.title } +
        tomorrow.map { t -> "Tomorrow" + (if (t.time.isEmpty()) "" else " ${t.time}") + " · " + t.title } +
        deadlines.map { deadlineLine(it, today) } +
        overdue.map { "Overdue · " + it.title }
    return Summary(title, text, if (lines.size > 7) lines.take(6) + "and ${lines.size - 6} more" else lines)
}
