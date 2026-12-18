package me.pallino.logic.recurrence

/**
 * The parent and each child selected by [resetChild] reopen, keeping only relative reminders.
 * The caller applies this plan to copies, preserving task identity, links, and fixed deadlines.
 */
class OccurrencePlan(
    val day: Int,
    val anchorDay: Int,
    val habit: HabitProgress,
    private val shift: Int,
) {
    fun resetChild(day: Int?, recurring: Boolean, reopen: (Int?) -> Unit) {
        if (!recurring) reopen(day?.plus(shift))
    }
}
