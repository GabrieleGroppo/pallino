package com.gabriele.pallino.data.time

import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/** The day the screens count from ("Today", "Overdue"): it moves on when the app comes back on a new day. */
interface TodayRepository {
    fun observeToday(): Flow<LocalDate>
}
