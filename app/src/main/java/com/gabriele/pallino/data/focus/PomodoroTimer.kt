package com.gabriele.pallino.data.focus

import com.gabriele.pallino.data.settings.PomodoroLengths
import java.time.Duration
import java.time.Instant

/**
 * The pomodoro on this phone: a focus, then its break. Kept as absolute times, so it goes on while the app is closed
 * and says the same when it opens again; the rules over it are in logic/focus.
 */
sealed interface PomodoroTimer {
    /** None going: the page offers to start one. */
    data object Stopped : PomodoroTimer

    /** Going since [startedAt] (its focus started then, its break follows), with the [lengths] it was started with. */
    data class Running(val startedAt: Instant, val lengths: PomodoroLengths) : PomodoroTimer

    /** Held [elapsed] into the focus and break, waiting to go on. */
    data class Paused(val elapsed: Duration, val lengths: PomodoroLengths) : PomodoroTimer
}
