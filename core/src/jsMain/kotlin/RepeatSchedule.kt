@file:OptIn(ExperimentalJsExport::class)

import me.pallino.logic.recurrence.*

/** A single calendar per tab, shared by calendar projections and completion. */
@JsExport
class RepeatSchedule(
    monthIndex: (Int) -> Int,
    dayOfMonth: (Int) -> Int,
    inMonth: (Int, Int) -> Int,
) {
    private val calendar = RecurrenceCalendar(monthIndex, dayOfMonth, inMonth)

    fun next(unit: String, interval: Int, fromCompletion: Boolean, anchorDay: Int?, scheduled: Int, completed: Int): Int =
        Recurrence(RepeatUnit.valueOf(unit), interval, fromCompletion, anchorDay).next(scheduled, completed, calendar)

    fun complete(
        unit: String, interval: Int, fromCompletion: Boolean, anchorDay: Int?, scheduled: Int, today: Int,
        total: Int, streak: Int, best: Int, lastCompleted: Int?, lastScheduled: Int?,
    ): CompletedOccurrence {
        val previous = HabitProgress(total, streak, best, lastCompleted, lastScheduled)
        val rule = Recurrence(RepeatUnit.valueOf(unit), interval, fromCompletion, anchorDay)
        return CompletedOccurrence(rule.complete(scheduled, today, previous, calendar))
    }

    fun currentStreak(streak: Int, day: Int?, done: Boolean, today: Int): Int =
        visibleStreak(streak, day, done, today)
}
