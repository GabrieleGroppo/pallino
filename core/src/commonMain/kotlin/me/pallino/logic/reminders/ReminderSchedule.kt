package me.pallino.logic.reminders

import me.pallino.data.tasks.ME
import me.pallino.logic.add.MORNING
import me.pallino.logic.add.Reminder

/** Local epoch minutes. The host resolves the time zone only when setting or checking an alarm. */
object ReminderSchedule {
    private val clock = Regex("(\\d{1,2}):(\\d{2})\\s*(AM|PM)", RegexOption.IGNORE_CASE)

    /** Read a stored 12-hour label, including those in older backups. */
    fun timeOf(label: String): Int? {
        if (label.isEmpty()) return null
        val match = clock.matchEntire(label.trim()) ?: return null
        val minutes = match.groupValues[2].toInt()
        if (minutes > 59) return null
        val hour = match.groupValues[1].toInt() % 12 + if (match.groupValues[3].equals("PM", true)) 12 else 0
        return hour * 60 + minutes
    }

    fun isRecipient(who: String) = who.isEmpty() || who == ME

    fun taskMoment(day: Int?, time: String): Double? = day?.let { it * 1440.0 + (timeOf(time) ?: MORNING) }

    fun reminderTime(reminder: Reminder, moment: Double?): Double? = when (reminder) {
        is Reminder.At -> reminder.time
        is Reminder.Before -> moment?.minus(reminder.minutes)
    }

    /** Explicit and automatic reminders share one slot per task and minute. A deadline never supplies a start. */
    fun times(day: Int?, time: String, who: String, done: Boolean, reminders: List<Reminder>, lead: Int?): List<Double> {
        if (done || !isRecipient(who)) return emptyList()
        val automatic = lead != null && day != null && time.isNotEmpty()
        if (reminders.isEmpty() && !automatic) return emptyList()
        val moment = taskMoment(day, time)
        val times = mutableSetOf<Double>()
        for (r in reminders) reminderTime(r, moment)?.let(times::add)
        if (automatic && moment != null && lead != null) times.add(moment - lead)
        return times.sorted()
    }

    /** A dated deadline without a time includes the whole day. At the exact deadline it is still on time. */
    fun deadlinePassed(day: Int?, time: String, now: Double, afterMinuteStart: Boolean = false): Boolean {
        if (day == null) return false
        val start = day * 1440.0
        val minute = timeOf(time) ?: return now >= start + 1440
        val end = start + minute
        return now > end || (afterMinuteStart && now == end)
    }
}
