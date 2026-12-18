// Adapted from Pallino Android (a591c29), AGPL-3.0-or-later. See LICENSE.
package me.pallino.logic.add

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
}
