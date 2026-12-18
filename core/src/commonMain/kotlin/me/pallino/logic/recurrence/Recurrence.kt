// Adapted from Pallino Android (a591c29), AGPL-3.0-or-later. See LICENSE.
package me.pallino.logic.recurrence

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

    fun first(today: Int): Int = if (unit == RepeatUnit.Weekday) {
        when (dayOfWeek(today)) { 6 -> today + 2; 7 -> today + 1; else -> today }
    } else today

    /** Skip missed periods in constant time. A fixed rule always moves at least one period. */
    fun next(scheduled: Int, completed: Int, calendar: RecurrenceCalendar): Int {
        val base = if (fromCompletion) completed else scheduled
        return when (unit) {
            RepeatUnit.Weekday -> first(maxOf(scheduled, completed) + 1)
            RepeatUnit.Day, RepeatUnit.Week -> {
                val step = if (unit == RepeatUnit.Day) interval else interval * 7
                base + (maxOf(0, completed - base) / step + 1) * step
            }
            RepeatUnit.Month, RepeatUnit.Year -> {
                val step = if (unit == RepeatUnit.Month) interval else interval * 12
                val anchor = if (fromCompletion) calendar.dayOfMonth(completed) else anchorDay ?: calendar.dayOfMonth(base)
                val start = calendar.monthIndex(base)
                val elapsed = calendar.monthIndex(completed) - start
                val target = start + maxOf(1, elapsed / step) * step
                val candidate = calendar.inMonth(target, anchor)
                if (candidate > completed) candidate else calendar.inMonth(target + step, anchor)
            }
        }
    }

    /** The old scheduled date, not the clamped next date, determines a missing month-end anchor. */
    fun complete(scheduled: Int, today: Int, previous: HabitProgress, calendar: RecurrenceCalendar): OccurrencePlan {
        val anchored = if (anchorDay == null) copy(anchorDay = calendar.dayOfMonth(scheduled)) else this
        val day = anchored.next(scheduled, today, calendar)
        val consecutive = today <= scheduled && previous.lastScheduled != null && previous.lastCompleted != null &&
            anchored.next(previous.lastScheduled, previous.lastCompleted, calendar) == scheduled
        val streak = if (consecutive) previous.streak.incrementCount() else 1
        val habit = HabitProgress(previous.total.incrementCount(), streak, maxOf(previous.best, streak), today, scheduled)
        return OccurrencePlan(day, anchored.anchorDay!!, habit, day - scheduled)
    }
}

// Older imports may already contain the largest count that Android can store.
private fun Int.incrementCount() = if (this == Int.MAX_VALUE) this else this + 1
