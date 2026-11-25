package com.gabriele.pallino.ui.focus

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.gabriele.pallino.AppContainer
import com.gabriele.pallino.data.focus.PomodoroRepository
import com.gabriele.pallino.data.focus.PomodoroTimer
import com.gabriele.pallino.data.settings.PomodoroLengths
import com.gabriele.pallino.data.settings.SettingsRepository
import com.gabriele.pallino.logic.focus.PomodoroPhase
import com.gabriele.pallino.logic.focus.at
import com.gabriele.pallino.logic.focus.paused
import com.gabriele.pallino.logic.focus.resumed
import com.gabriele.pallino.logic.focus.skipped
import com.gabriele.pallino.logic.focus.startPomodoro
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalTime

/**
 * The Pomodoro page, and the tomato on Focus. [lengths] are the ones set for the next pomodoro; while one is going
 * ([phase] not null) it keeps the lengths it was started with, [left] of its phase's [length] to go.
 */
data class PomodoroUiState(
    val isLoading: Boolean = true,
    val lengths: PomodoroLengths = PomodoroLengths(),
    /** The focus or the break going on; null when no pomodoro is. */
    val phase: PomodoroPhase? = null,
    /** What is left of the phase, rounded up to the second; with none going, the whole focus to come. */
    val left: Duration = lengths.focus,
    val length: Duration = lengths.focus,
    val running: Boolean = false,
    /** When the phase ends, while it runs. */
    val endsAt: LocalTime? = null,
) {
    /** How much of the phase has gone, from 0 to 1. */
    val progress: Float get() = if (length.isZero) 0f else (1f - left.toMillis().toFloat() / length.toMillis()).coerceIn(0f, 1f)
}

sealed interface PomodoroAction {
    data object Start : PomodoroAction
    data object Pause : PomodoroAction
    data object Resume : PomodoroAction
    /** Ends the focus now (the break starts), or the break (the pomodoro is over). */
    data object Skip : PomodoroAction
    data object Stop : PomodoroAction
    /** The focus [by] steps longer (negative: shorter). */
    data class FocusChanged(val by: Int) : PomodoroAction
    /** The break [by] minutes longer (negative: shorter). */
    data class BreakChanged(val by: Int) : PomodoroAction
}

/** A focus, then a break, timed on the phone: started, paused, skipped or stopped here, and the lengths set. */
class PomodoroViewModel(
    private val settings: SettingsRepository,
    private val pomodoro: PomodoroRepository,
    private val clock: Clock = Clock.systemDefaultZone(),
) : ViewModel() {
    private val lengths: Flow<PomodoroLengths> = settings.observeSettings().map { it.pomodoro }.distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<PomodoroUiState> = combine(lengths, pomodoro.observeTimer().flatMapLatest(::ticks)) { l, (timer, now) ->
        val moment = timer.at(now)
        if (moment == null) PomodoroUiState(isLoading = false, lengths = l)
        else PomodoroUiState(
            isLoading = false, lengths = l, phase = moment.phase, left = moment.left.roundedUp(), length = moment.length,
            running = moment.running, endsAt = moment.endsAt?.atZone(clock.zone)?.toLocalTime()?.withSecond(0)?.withNano(0),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PomodoroUiState())

    /** The [timer] at each second its countdown shows, while it runs; once, as it is, when it doesn't. */
    private fun ticks(timer: PomodoroTimer): Flow<Pair<PomodoroTimer, Instant>> = flow {
        while (true) {
            val now = clock.instant()
            emit(timer to now)
            val left = timer.at(now)?.takeIf { it.running }?.left ?: break
            // up to the next whole second left, when the countdown changes (and the break follows the focus)
            delay((left.toMillis() % 1000).takeIf { it > 0 } ?: 1000)
        }
    }

    fun onAction(action: PomodoroAction) {
        viewModelScope.launch {
            val now = clock.instant()
            when (action) {
                PomodoroAction.Start -> pomodoro.setTimer(startPomodoro(settings.getSettings().pomodoro, now))
                PomodoroAction.Pause -> pomodoro.setTimer(pomodoro.getTimer().paused(now))
                PomodoroAction.Resume -> pomodoro.setTimer(pomodoro.getTimer().resumed(now))
                PomodoroAction.Skip -> pomodoro.setTimer(pomodoro.getTimer().skipped(now))
                PomodoroAction.Stop -> pomodoro.setTimer(PomodoroTimer.Stopped)
                is PomodoroAction.FocusChanged -> settings.updateSettings { it.copy(pomodoro = it.pomodoro.focusBy(action.by)) }
                is PomodoroAction.BreakChanged -> settings.updateSettings { it.copy(pomodoro = it.pomodoro.breakBy(action.by)) }
            }
        }
    }

    companion object {
        /** Whole seconds, up: 24:59.2 left shows 25:00, and the start shows the whole length. */
        private fun Duration.roundedUp(): Duration = Duration.ofSeconds((toMillis() + 999) / 1000)

        fun factory(container: AppContainer) = viewModelFactory {
            initializer { PomodoroViewModel(container.settings, requireNotNull(container.pomodoro), container.clock) }
        }
    }
}
