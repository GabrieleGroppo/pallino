package com.gabriele.pallino.data.time

import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.LocalDateTime

/** The day the screens count from ("Today", "Overdue"): it moves on when the app comes back on a new day. */
interface TodayRepository {
    fun observeToday(): Flow<LocalDate>

    /**
     * The time it is, to the minute: emits at once, then at the start of every minute while it is collected (a task
     * with a day and a time goes in progress as its minute comes).
     */
    fun observeNow(): Flow<LocalDateTime>

    /** Moves today on to [day], or to the clock's day: when the app comes back, or an alarm wakes it up. */
    suspend fun refresh(day: LocalDate? = null)
}
