package com.gabriele.pallino.logic

import com.gabriele.pallino.data.Reminder
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.TaskId
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

// compiled once, not at every call
private val AMOUNT_UNIT = Regex("(\\d+)\\s?(min|m|h|d)")
private val PART_OR_AT = Regex("\\b($PART|at|alle|ore)\\b")
private val CLOCK_TIME = Regex("(\\d{1,2})(?:[:.](\\d{2}))?\\s?(am|pm)?")
private val REMINDER = Regex(REMINDER_RE)
private val REMINDER_AT_CURSOR = Regex("(?<!\\S);([\\p{L}\\p{N}:]*)$")


/** A reminder with a day and no time goes off in the morning; so does one relative to a task with no time. */
val MORNING: LocalTime = LocalTime.of(9, 0)

/** The hours of "morning", "afternoon", "evening" and "night" (also "tonight"), and the same in Italian, in a reminder. */
val DAY_PARTS: Map<String, LocalTime> = mapOf(
    "morning" to MORNING,
    "afternoon" to LocalTime.of(15, 0),
    "evening" to LocalTime.of(19, 0),
    "night" to LocalTime.of(21, 0),
    "mattina" to MORNING,
    "pomeriggio" to LocalTime.of(15, 0),
    "sera" to LocalTime.of(19, 0),
    "notte" to LocalTime.of(21, 0),
)

private const val PART = "morning|afternoon|evening|night|mattina|pomeriggio|sera|notte"
private const val TIME = "\\d{1,2}(?:[:.]\\d{2})?\\s?(?:am|pm)?"
/** "at" before a time, or "alle" / "alle ore" / "ore". */
private const val AT = "(?:at|alle(?:\\s+ore)?|ore)\\s+"
private const val DATE = "${TaskParse.DW}|\\d{1,2}/\\d{1,2}"

/**
 * ";" and what follows, in lower-case text: a duration before the task ("30m", "1h", "2d", "10 min"), or a day,
 * a part of the day and a time, each optional but not all ("tomorrow morning", "fri at 18:00", "evening", "10am").
 * Only at the start of a word, so "a;b" is left alone; group 1 is what follows ";". In Italian too: ";domani
 * mattina", ";venerdì alle 18", ";stasera".
 */
const val REMINDER_RE =
    "(?<!\\S);(\\d+\\s?(?:min|m|h|d)\\b|(?:(?:$DATE)(?:\\s+(?:$PART))?(?:\\s+(?:$AT)?$TIME)?|(?:$PART)(?:\\s+(?:$AT)?$TIME)?|(?:$AT)?$TIME)(?![\\p{L}\\p{N}:]))"

/**
 * The reminder that [expr] (what follows ";") stands for, at [now]. A day alone means its morning; a time or a part
 * of the day alone means the next one to come; a weekday already gone by this week means next week's.
 */
fun parseReminder(expr: String, now: LocalDateTime = LocalDateTime.now()): Reminder? {
    val e = expr.trim().lowercase()
    AMOUNT_UNIT.matchEntire(e)?.let { m ->
        val unit = when (m.groupValues[2]) {
            "h" -> 60
            "d" -> 24 * 60
            else -> 1
        }
        return Reminder.Before(m.groupValues[1].toInt() * unit)
    }
    val today = now.toLocalDate()
    val dateWord = Regex("^(?:${TaskParse.DW}|\\d{1,2}/\\d{1,2})").find(e)?.value
    val rest = e.removePrefix(dateWord.orEmpty())
    val part = Regex("\\b($PART)\\b").find(rest)?.value
    val italian = Regex("\\b(alle|ore)\\b").containsMatchIn(rest)
    // what is left once the day, the part of the day and "at" are out: nothing, or exactly a time
    val left = rest.replace(PART_OR_AT, "").trim()
    val time = if (left.isEmpty()) null else (CLOCK_TIME.matchEntire(left) ?: return null).let { m ->
        var h = m.groupValues[1].toInt()
        val min = m.groupValues[2].ifEmpty { "0" }.toInt()
        when {
            m.groupValues[3] == "pm" -> if (h < 12) h += 12
            m.groupValues[3] == "am" -> if (h == 12) h = 0
            // "tomorrow evening at 8", "domani sera alle 8": 20:00
            part != null && part !in setOf("morning", "mattina") && h < 12 -> h += 12
            // "alle 5" is in the afternoon, as for a task's time (see italianTime)
            italian && part == null && m.groupValues[2].isEmpty() && h in 1..6 -> h += 12
        }
        if (h > 23 || min > 59) return null
        LocalTime.of(h, min)
    }
    if (dateWord == null && part == null && time == null) return null
    val at = time ?: part?.let { DAY_PARTS[it] } ?: when (dateWord) {
        "tonight", "stanotte" -> DAY_PARTS.getValue("night")
        "stasera" -> DAY_PARTS.getValue("evening")
        else -> MORNING
    }
    if (dateWord == null) {
        val first = today.atTime(at)
        return Reminder.At(if (first.isAfter(now)) first else first.plusDays(1))
    }
    var moment = today.plusDays(dayOffset(dateWord, today).toLong()).atTime(at)
    val weekday = dateWord.take(3) in setOf("mon", "tue", "wed", "thu", "fri", "sat", "sun", "lun", "mar", "mer", "gio", "ven", "sab", "dom")
    if (weekday && !moment.isAfter(now)) moment = moment.plusDays(7)
    return Reminder.At(moment)
}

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
fun durationLabel(minutes: Int): String = when {
    minutes % (24 * 60) == 0 -> (minutes / (24 * 60)).let { "$it " + if (it == 1) "day" else "days" }
    minutes >= 60 -> "${minutes / 60} h" + if (minutes % 60 != 0) " ${minutes % 60} min" else ""
    else -> "$minutes min"
}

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
