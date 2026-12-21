package me.pallino.logic.add

/** Local epoch minutes can exceed Int.MAX_VALUE when a year is written explicitly. */
sealed interface Reminder {
    data class Before(val minutes: Int) : Reminder
    data class At(val time: Double) : Reminder
}
