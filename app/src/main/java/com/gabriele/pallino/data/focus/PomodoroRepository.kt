package com.gabriele.pallino.data.focus

import kotlinx.coroutines.flow.Flow

/**
 * The pomodoro going on this phone, kept so that it outlasts the app being closed. It belongs to the phone: it is
 * not in backups and not synced. Reads and writes are main-safe.
 */
interface PomodoroRepository {
    /** The timer as it is, then each change. */
    fun observeTimer(): Flow<PomodoroTimer>

    /** The timer as it is now, once: for an alarm, not for a screen. */
    suspend fun getTimer(): PomodoroTimer

    /** Takes the place of the timer, whole; if it can't be kept on the phone, it still holds until the app closes. */
    suspend fun setTimer(timer: PomodoroTimer)
}
