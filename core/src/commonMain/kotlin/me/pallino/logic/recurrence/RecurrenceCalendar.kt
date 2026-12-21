package me.pallino.logic.recurrence

// Monday is 1. Day zero (1970-01-01) was a Thursday.
internal fun dayOfWeek(day: Int) = (day.mod(7) + 3) % 7 + 1

/**
 * Calendar primitives supplied by java.time or the web's UTC calendar.
 * A month is year * 12 + month - 1. [inMonth] clamps a requested day to the last day of the month.
 * All other dates are local epoch days. No time zone or time of day crosses this boundary.
 */
class RecurrenceCalendar(
    val monthIndex: (Int) -> Int,
    val dayOfMonth: (Int) -> Int,
    val inMonth: (month: Int, day: Int) -> Int,
)
