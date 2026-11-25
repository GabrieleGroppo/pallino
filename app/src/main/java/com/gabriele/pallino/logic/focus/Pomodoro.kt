package com.gabriele.pallino.logic.focus

import com.gabriele.pallino.data.focus.PomodoroTimer
import com.gabriele.pallino.data.settings.PomodoroLengths
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** The two parts of a pomodoro: the focus, then the break. */
enum class PomodoroPhase { Focus, Break }

/**
 * A pomodoro at one moment: in its [phase], [left] of [length] to go. [endsAt] is when the phase ends, while it runs
 * (null while paused).
 */
data class PomodoroMoment(val phase: PomodoroPhase, val left: Duration, val length: Duration, val endsAt: Instant?) {
    val running: Boolean get() = endsAt != null
}

/** The end of a phase: when it comes, and which phase it ends. */
data class PomodoroEnd(val phase: PomodoroPhase, val at: Instant)

/** A pomodoro that starts [now], with its focus. */
fun startPomodoro(lengths: PomodoroLengths, now: Instant): PomodoroTimer = PomodoroTimer.Running(now, lengths)

/** How far into the focus and break the timer is at [now] (never before its start). */
private fun PomodoroTimer.elapsedAt(now: Instant): Duration = when (this) {
    PomodoroTimer.Stopped -> Duration.ZERO
    is PomodoroTimer.Running -> maxOf(Duration.between(startedAt, now), Duration.ZERO)
    is PomodoroTimer.Paused -> elapsed
}

private val PomodoroTimer.lengthsOrNull: PomodoroLengths?
    get() = when (this) {
        PomodoroTimer.Stopped -> null
        is PomodoroTimer.Running -> lengths
        is PomodoroTimer.Paused -> lengths
    }

/** Where the pomodoro is at [now]; null when none is going: stopped, or its break is over. */
fun PomodoroTimer.at(now: Instant): PomodoroMoment? {
    val l = lengthsOrNull ?: return null
    val elapsed = elapsedAt(now)
    val total = l.focus + l.pause
    val (phase, length, end) = when {
        elapsed < l.focus -> Triple(PomodoroPhase.Focus, l.focus, l.focus)
        elapsed < total -> Triple(PomodoroPhase.Break, l.pause, total)
        else -> return null
    }
    val left = end - elapsed
    return PomodoroMoment(phase, left, length, if (this is PomodoroTimer.Running) now + left else null)
}

/** Held where it is; a pomodoro whose break is over just stops. */
fun PomodoroTimer.paused(now: Instant): PomodoroTimer = when (this) {
    is PomodoroTimer.Running -> lengths.takeIf { at(now) != null }?.let { PomodoroTimer.Paused(elapsedAt(now), it) } ?: PomodoroTimer.Stopped
    else -> this
}

/** Going on from where it was held. */
fun PomodoroTimer.resumed(now: Instant): PomodoroTimer = when (this) {
    is PomodoroTimer.Paused -> PomodoroTimer.Running(now - elapsed, lengths)
    else -> this
}

/** The focus ends now and the break starts (held, if the timer was); skipping the break stops the pomodoro. */
fun PomodoroTimer.skipped(now: Instant): PomodoroTimer {
    val l = lengthsOrNull ?: return this
    if (at(now)?.phase != PomodoroPhase.Focus) return PomodoroTimer.Stopped
    return when (this) {
        is PomodoroTimer.Running -> PomodoroTimer.Running(now - l.focus, l)
        else -> PomodoroTimer.Paused(l.focus, l)
    }
}

/** The next end of a phase after [now], while the timer runs: what its alarm is set for. */
fun PomodoroTimer.nextEnd(now: Instant): PomodoroEnd? {
    if (this !is PomodoroTimer.Running) return null
    return ends().firstOrNull { it.at.isAfter(now) }
}

/** The last end of a phase at or before [now], while the timer runs: what an alarm going off announces. */
fun PomodoroTimer.lastEnd(now: Instant): PomodoroEnd? {
    if (this !is PomodoroTimer.Running) return null
    return ends().lastOrNull { !it.at.isAfter(now) }
}

private fun PomodoroTimer.Running.ends() = listOf(
    PomodoroEnd(PomodoroPhase.Focus, startedAt + lengths.focus),
    PomodoroEnd(PomodoroPhase.Break, startedAt + lengths.focus + lengths.pause),
)

/** "24:59" for what is left, rounded up to the second (so the start shows the whole length); "1:29:59" from an hour. */
fun countdownLabel(left: Duration): String {
    val seconds = (left.toMillis() + 999).coerceAtLeast(0) / 1000
    val h = seconds / 3600
    val m = seconds / 60 % 60
    val s = seconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

/** "15:25", the time of day [at] comes in [zone], as the app writes times. */
fun clockLabel(at: Instant, zone: ZoneId): String = at.atZone(zone).toLocalTime().let { "%d:%02d".format(it.hour, it.minute) }
