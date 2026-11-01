package com.gabriele.pallino.data.time

import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/** The day the screens count from ("Today", "Overdue"): it moves on when the app comes back on a new day. */
interface TodayRepository {
    fun observeToday(): Flow<LocalDate>

    /** Moves today on to [day], or to the clock's day: when the app comes back, or an alarm wakes it up. */
    suspend fun refresh(day: LocalDate? = null)
}
