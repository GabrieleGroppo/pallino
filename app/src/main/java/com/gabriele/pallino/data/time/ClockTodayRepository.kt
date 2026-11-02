package com.gabriele.pallino.data.time

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.Clock
import java.time.LocalDate

/** Today by [clock], moved on by [refresh]: when the app comes back on a new day, or an alarm wakes it up. */
class ClockTodayRepository(private val clock: Clock = Clock.systemDefaultZone()) : TodayRepository {
    private val today = MutableStateFlow(LocalDate.now(clock))

    override fun observeToday(): Flow<LocalDate> = today

    override suspend fun refresh(day: LocalDate?) {
        today.value = day ?: LocalDate.now(clock)
    }
}
