@file:OptIn(ExperimentalJsExport::class)

import me.pallino.logic.recurrence.OccurrencePlan

@JsExport
class CompletedOccurrence internal constructor(private val plan: OccurrencePlan) {
    val day = plan.day
    val anchorDay = plan.anchorDay
    val total = plan.habit.total
    val streak = plan.habit.streak
    val best = plan.habit.best
    val lastCompleted = plan.habit.lastCompleted!!
    val lastScheduled = plan.habit.lastScheduled!!

    fun resetChild(day: Int?, recurring: Boolean, reopen: (Int?) -> Unit) =
        plan.resetChild(day, recurring, reopen)
}
