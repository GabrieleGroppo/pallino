package me.pallino.logic.recurrence

data class HabitProgress(
    val total: Int = 0,
    val streak: Int = 0,
    val best: Int = 0,
    val lastCompleted: Int? = null,
    val lastScheduled: Int? = null,
)

/** Overdue hides a streak without losing its record or rewriting history. */
fun visibleStreak(streak: Int, day: Int?, done: Boolean, today: Int): Int =
    if (!done && day != null && day < today) 0 else streak
