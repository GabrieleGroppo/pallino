// Adapted from Pallino Android (a591c29), AGPL-3.0-or-later. See LICENSE.
package me.pallino.logic.add

// compiled once, not at every call
private val AMOUNT_UNIT = Regex("(\\d+)\\s?(min|m|h|d)")
private val PART_OR_AT = Regex("\\b($PART|at|alle|ore)\\b")
private val CLOCK_TIME = Regex("(\\d{1,2})(?:[:.](\\d{2}))?\\s?(am|pm)?")
private val DATE_START = Regex("^(?:${TaskParse.DW}|$NUMERIC_DAY)")
private val PART_WORD = Regex("\\b($PART)\\b")
private val ITALIAN_TIME_WORD = Regex("\\b(alle|ore)\\b")

/** A reminder with a day and no time goes off in the morning; so does one relative to a task with no time. */
val MORNING: Int = timeOfDay(9, 0)

/** The hours of "morning", "afternoon", "evening" and "night" (also "tonight"), and the same in Italian, in a reminder. */
val DAY_PARTS: Map<String, Int> = mapOf(
    "morning" to MORNING,
    "afternoon" to timeOfDay(15, 0),
    "evening" to timeOfDay(19, 0),
    "night" to timeOfDay(21, 0),
    "mattina" to MORNING,
    "pomeriggio" to timeOfDay(15, 0),
    "sera" to timeOfDay(19, 0),
    "notte" to timeOfDay(21, 0),
)

private const val PART = "morning|afternoon|evening|night|mattina|pomeriggio|sera|notte"
private const val TIME = "\\d{1,2}(?:[:.]\\d{2})?\\s?(?:am|pm)?"
/** "at" before a time, or "alle" / "alle ore" / "ore". */
private const val AT = "(?:at|alle(?:\\s+ore)?|ore)\\s+"
private const val DATE = "${TaskParse.DW}|$NUMERIC_DAY"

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
fun parseReminder(expr: String, now: Double, calendar: AddCalendar): Reminder? {
    val e = expr.trim().lowercase()
    AMOUNT_UNIT.matchEntire(e)?.let { m ->
        val unit = when (m.groupValues[2]) {
            "h" -> 60
            "d" -> 24 * 60
            else -> 1
        }
        val amount = m.groupValues[1].toIntOrNull() ?: return null
        if (amount > Int.MAX_VALUE / unit) return null
        return Reminder.Before(amount * unit)
    }
    val today = dayOfMoment(now)
    val dateWord = DATE_START.find(e)?.value
    if (dateWord != null && !calendar.dayWordExists(dateWord)) return null
    val rest = e.removePrefix(dateWord.orEmpty())
    val part = PART_WORD.find(rest)?.value
    val italian = ITALIAN_TIME_WORD.containsMatchIn(rest)
    // what is left once the day, the part of the day and "at" are out: nothing, or exactly a time
    val left = rest.replace(PART_OR_AT, "").trim()
    val time = if (left.isEmpty()) null else (CLOCK_TIME.matchEntire(left) ?: return null).let { m ->
        var h = m.groupValues[1].toInt()
        val min = m.groupValues[2].ifEmpty { "0" }.toInt()
        if (m.groupValues[3].isNotEmpty() && h !in 1..12) return null
        when {
            m.groupValues[3] == "pm" -> if (h < 12) h += 12
            m.groupValues[3] == "am" -> if (h == 12) h = 0
            // "tomorrow evening at 8", "domani sera alle 8": 20:00
            part != null && part !in setOf("morning", "mattina") && h < 12 -> h += 12
            // "alle 5" is in the afternoon, as for a task's time (see italianTime)
            italian && part == null && m.groupValues[2].isEmpty() && h in 1..6 -> h += 12
        }
        if (h > 23 || min > 59) return null
        timeOfDay(h, min)
    }
    if (dateWord == null && part == null && time == null) return null
    val at = time ?: part?.let { DAY_PARTS[it] } ?: when (dateWord) {
        "tonight", "stanotte" -> DAY_PARTS.getValue("night")
        "stasera" -> DAY_PARTS.getValue("evening")
        else -> MORNING
    }
    if (dateWord == null) {
        val first = today * 1440.0 + at
        return Reminder.At(if (first > now) first else first + 1440)
    }
    var moment = (today + calendar.dayOffset(dateWord, today)) * 1440.0 + at
    val weekday = dateWord.take(3) in setOf("mon", "tue", "wed", "thu", "fri", "sat", "sun", "lun", "mar", "mer", "gio", "ven", "sab", "dom")
    if (weekday && moment <= now) moment += 7 * 1440
    return Reminder.At(moment)
}

/** "10 min", "1 h 30 min", "2 days". */
fun durationLabel(minutes: Int): String = when {
    minutes % (24 * 60) == 0 -> (minutes / (24 * 60)).let { "$it " + if (it == 1) "day" else "days" }
    minutes >= 60 -> "${minutes / 60} h" + if (minutes % 60 != 0) " ${minutes % 60} min" else ""
    else -> "$minutes min"
}

private fun timeOfDay(h: Int, min: Int) = h * 60 + min
internal fun dayOfMoment(now: Double) = kotlin.math.floor(now / 1440).toInt()

fun reminderLabel(r: Reminder, today: Int, calendar: AddCalendar): String = when (r) {
    is Reminder.At -> {
        val date = dayOfMoment(r.time)
        val day = when (date - today) { 0 -> "Today"; 1 -> "Tomorrow"; else -> calendar.dateLabel(date) }
        "$day, " + formatTime(hhmm((r.time - date * 1440.0).toInt()))
    }
    is Reminder.Before -> if (r.minutes == 0) "At its time" else durationLabel(r.minutes) + " before"
}
