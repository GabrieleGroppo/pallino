package me.pallino.logic.pool

import java.time.YearMonth

/** When the tasks of a section are, in the order the pool shows them. */
enum class PoolTime { Overdue, Today, Tomorrow, ThisWeek, NextWeek, Month, NoDate, Done }

/** What the tasks of a section have in common. */
sealed interface PoolGroup {
    /** One stretch of time; [month] for the ones further than next week. The tasks done are one too, whatever the rest is divided by. */
    data class When(val time: PoolTime, val month: YearMonth? = null) : PoolGroup

    /** The project [tag] calls up; null for the tasks that are in none. */
    data class Of(val tag: PoolTag?) : PoolGroup

    /** 1 is the most urgent; 4 is none. */
    data class Urgency(val priority: Int) : PoolGroup

    /** The tasks of [person]; null for the user's. */
    data class For(val person: String?) : PoolGroup
}
