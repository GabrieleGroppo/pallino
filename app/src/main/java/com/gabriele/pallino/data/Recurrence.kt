package com.gabriele.pallino.data

import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Calendar periods, or Monday to Friday. */
enum class RepeatUnit(val label: String) { Day("day"), Week("week"), Month("month"), Year("year"), Weekday("weekday") }

/** [fromCompletion] is Todoist's `every!`; otherwise the next date follows the scheduled date. */
data class Recurrence(
    val unit: RepeatUnit = RepeatUnit.Day,
    val interval: Int = 1,
    val fromCompletion: Boolean = false,
    /** Keeps the 31st (and February 29) after a shorter month. Filled in when the rule is saved. */
    val anchorDay: Int? = null,
) {
    init {
        require(interval in 1..999)
        require(anchorDay == null || anchorDay in 1..31)
        require(unit != RepeatUnit.Weekday || interval == 1)
    }

    val label: String get() = (if (unit == RepeatUnit.Weekday) "Every weekday" else
        "Every " + (if (interval == 1) "" else "$interval ") + unit.label + (if (interval == 1) "" else "s")) +
        if (fromCompletion) " after completion" else ""

    /** First scheduled day, today unless the rule only allows weekdays. */
    fun first(today: LocalDate): LocalDate = if (unit == RepeatUnit.Weekday) weekdayOnOrAfter(today) else today

    /** Strictly after completion for a fixed schedule; missed dates are skipped without creating tasks. */
    fun next(scheduled: LocalDate, completed: LocalDate): LocalDate {
        if (unit == RepeatUnit.Weekday) return weekdayOnOrAfter(maxOf(scheduled, completed).plusDays(1))
        val base = if (fromCompletion) completed else scheduled
        val anchor = if (fromCompletion) completed.dayOfMonth else anchorDay ?: scheduled.dayOfMonth
        fun at(n: Long): LocalDate = when (unit) {
            RepeatUnit.Day -> base.plusDays(n * interval)
            RepeatUnit.Week -> base.plusWeeks(n * interval)
            RepeatUnit.Month -> base.plusMonths(n * interval).let { it.withDayOfMonth(minOf(anchor, it.lengthOfMonth())) }
            RepeatUnit.Year -> base.plusYears(n * interval).let { it.withDayOfMonth(minOf(anchor, it.lengthOfMonth())) }
            RepeatUnit.Weekday -> error("Handled above")
        }
        val elapsed = when (unit) {
            RepeatUnit.Day -> ChronoUnit.DAYS.between(base, completed)
            RepeatUnit.Week -> ChronoUnit.WEEKS.between(base, completed)
            RepeatUnit.Month -> ChronoUnit.MONTHS.between(base.withDayOfMonth(1), completed.withDayOfMonth(1))
            RepeatUnit.Year -> (completed.year - base.year).toLong()
            RepeatUnit.Weekday -> 0L
        }
        var n = maxOf(1L, elapsed / interval)
        var next = at(n)
        while (!next.isAfter(completed)) next = at(++n)
        return next
    }
}

private fun weekdayOnOrAfter(date: LocalDate): LocalDate = when (date.dayOfWeek) {
    DayOfWeek.SATURDAY -> date.plusDays(2)
    DayOfWeek.SUNDAY -> date.plusDays(1)
    else -> date
}

/** Bounded habit statistics: completing a habit never accumulates extra task rows. */
data class HabitProgress(
    val total: Int = 0,
    val streak: Int = 0,
    val best: Int = 0,
    val lastCompleted: LocalDate? = null,
    val lastScheduled: LocalDate? = null,
) {
    fun completed(rule: Recurrence, scheduled: LocalDate, today: LocalDate): HabitProgress {
        val consecutive = lastScheduled != null && lastCompleted != null &&
            rule.next(lastScheduled, lastCompleted) == scheduled && !today.isAfter(scheduled)
        val nextStreak = if (consecutive) streak + 1 else 1
        return HabitProgress(total + 1, nextStreak, maxOf(best, nextStreak), today, scheduled)
    }
}

/** No streak while the current occurrence is overdue; its best and total are never lost. */
fun Task.currentStreak(today: LocalDate): Int = if (day?.isBefore(today) == true && !done) 0 else habit.streak

/** JSON shared by SQLite and backups; missing fields in older files mean an ordinary task. */
object RecurrenceCodec {
    fun json(r: Recurrence): JSONObject = JSONObject().put("unit", r.unit.name).put("interval", r.interval)
        .put("fromCompletion", r.fromCompletion).put("anchorDay", r.anchorDay ?: JSONObject.NULL)

    fun read(o: JSONObject?): Recurrence? = o?.let {
        runCatching {
            Recurrence(RepeatUnit.valueOf(it.getString("unit")), it.optInt("interval", 1), it.optBoolean("fromCompletion"),
                if (it.isNull("anchorDay")) null else it.getInt("anchorDay"))
        }.getOrNull()
    }

    fun encode(r: Recurrence?): String = r?.let { json(it).toString() }.orEmpty()
    fun decode(text: String): Recurrence? = runCatching { read(JSONObject(text)) }.orNullLogged("reading a recurrence")
}

object HabitCodec {
    fun json(h: HabitProgress): JSONObject = JSONObject().put("total", h.total).put("streak", h.streak).put("best", h.best)
        .put("lastCompleted", h.lastCompleted?.toString() ?: JSONObject.NULL)
        .put("lastScheduled", h.lastScheduled?.toString() ?: JSONObject.NULL)

    fun read(o: JSONObject?): HabitProgress = o?.let {
        runCatching {
            HabitProgress(it.optInt("total").coerceAtLeast(0), it.optInt("streak").coerceAtLeast(0), it.optInt("best").coerceAtLeast(0),
                if (it.isNull("lastCompleted")) null else LocalDate.parse(it.getString("lastCompleted")),
                if (it.isNull("lastScheduled")) null else LocalDate.parse(it.getString("lastScheduled")))
        }.getOrDefault(HabitProgress())
    } ?: HabitProgress()

    fun encode(h: HabitProgress): String = json(h).toString()
    fun decode(text: String): HabitProgress = runCatching { read(JSONObject(text)) }.getOrDefault(HabitProgress())
}
