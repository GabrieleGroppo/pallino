package com.gabriele.pallino.data.focus

import kotlinx.coroutines.flow.MutableStateFlow

/** The pomodoro in memory, for ViewModel tests: the test sets [timer] and reads it back. */
class FakePomodoroRepository(timer: PomodoroTimer = PomodoroTimer.Stopped) : PomodoroRepository {
    val timer = MutableStateFlow(timer)
    override fun observeTimer() = timer
    override suspend fun getTimer() = timer.value
    override suspend fun setTimer(timer: PomodoroTimer) { this.timer.value = timer }
}
