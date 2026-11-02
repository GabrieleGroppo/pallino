package com.gabriele.pallino.data.time

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/** Today by [clock], moved on by [refresh]: when the app comes back on a new day, or an alarm wakes it up. */
class ClockTodayRepository(private val clock: Clock = Clock.systemDefaultZone()) : TodayRepository {
    private val today = MutableStateFlow(LocalDate.now(clock))

    override fun observeToday(): Flow<LocalDate> = today

    override fun observeNow(): Flow<LocalDateTime> = flow {
        while (true) {
            val minute = LocalDateTime.now(clock).truncatedTo(ChronoUnit.MINUTES)
            emit(minute)
            // to the start of the next minute (at least a moment, should the clock go back)
            delay(Duration.between(LocalDateTime.now(clock), minute.plusMinutes(1)).toMillis().coerceAtLeast(MIN_WAIT_MS))
        }
    }.distinctUntilChanged()

    override suspend fun refresh(day: LocalDate?) {
        today.value = day ?: LocalDate.now(clock)
    }

    private companion object {
        const val MIN_WAIT_MS = 50L
    }
}
