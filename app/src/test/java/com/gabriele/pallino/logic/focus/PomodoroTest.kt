package com.gabriele.pallino.logic.focus

import com.gabriele.pallino.data.focus.PomodoroTimer
import com.gabriele.pallino.data.settings.PomodoroLengths
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** A pomodoro's focus, then its break, worked out from when it started: paused, resumed, skipped, and its alarms. */
class PomodoroTest {
    private val start = Instant.parse("2026-11-23T09:00:00Z")
    private val lengths = PomodoroLengths(focusMinutes = 25, breakMinutes = 5)
    private val running = startPomodoro(lengths, start)
    private fun min(m: Long) = Duration.ofMinutes(m)
    private fun at(m: Long, s: Long = 0) = start + min(m) + Duration.ofSeconds(s)

    @Test fun theFocusComesFirstThenTheBreakThenNothing() {
        assertEquals(PomodoroMoment(PomodoroPhase.Focus, min(25), min(25), at(25)), running.at(start))
        assertEquals(PomodoroMoment(PomodoroPhase.Focus, min(15), min(25), at(25)), running.at(at(10)))
        assertEquals(PomodoroMoment(PomodoroPhase.Break, min(5), min(5), at(30)), running.at(at(25)))
        assertEquals(PomodoroMoment(PomodoroPhase.Break, Duration.ofSeconds(1), min(5), at(30)), running.at(at(29, 59)))
        assertNull(running.at(at(30)))
        assertNull(PomodoroTimer.Stopped.at(start))
    }

    @Test fun aClockSetBackBeforeTheStartShowsTheWholeFocus() {
        assertEquals(min(25), running.at(start - min(3))!!.left)
    }

    @Test fun pausedItHoldsWhereItWasAndGoesOnFromThere() {
        val paused = running.paused(at(10))
        assertEquals(PomodoroTimer.Paused(min(10), lengths), paused)
        // an hour later, still 15 minutes of focus left, and no end to ring for
        assertEquals(PomodoroMoment(PomodoroPhase.Focus, min(15), min(25), null), paused.at(at(70)))
        assertNull(paused.nextEnd(at(70)))
        val resumed = paused.resumed(at(70))
        assertEquals(PomodoroMoment(PomodoroPhase.Focus, min(15), min(25), at(85)), resumed.at(at(70)))
        assertEquals(PomodoroEnd(PomodoroPhase.Focus, at(85)), resumed.nextEnd(at(70)))
    }

    @Test fun pausingAPomodoroWhoseBreakIsOverStopsIt() {
        assertEquals(PomodoroTimer.Stopped, running.paused(at(31)))
        assertEquals(PomodoroTimer.Stopped, PomodoroTimer.Stopped.paused(at(1)))
        assertEquals(running, running.resumed(at(3)))
    }

    @Test fun skippingTheFocusStartsTheBreakNowAndSkippingTheBreakStops() {
        val skipped = running.skipped(at(10))
        assertEquals(PomodoroMoment(PomodoroPhase.Break, min(5), min(5), at(15)), skipped.at(at(10)))
        assertEquals(PomodoroTimer.Stopped, skipped.skipped(at(12)))
        // held, the break waits whole
        val held = running.paused(at(10)).skipped(at(20))
        assertEquals(PomodoroTimer.Paused(min(25), lengths), held)
        assertEquals(PomodoroMoment(PomodoroPhase.Break, min(5), min(5), null), held.at(at(40)))
        assertEquals(PomodoroTimer.Stopped, held.skipped(at(41)))
        assertEquals(PomodoroTimer.Stopped, PomodoroTimer.Stopped.skipped(at(1)))
    }

    @Test fun theAlarmIsForTheNextEndAndAnnouncesTheLastOne() {
        assertEquals(PomodoroEnd(PomodoroPhase.Focus, at(25)), running.nextEnd(start))
        assertNull(running.lastEnd(at(24, 59)))
        assertEquals(PomodoroEnd(PomodoroPhase.Focus, at(25)), running.lastEnd(at(25)))
        assertEquals(PomodoroEnd(PomodoroPhase.Break, at(30)), running.nextEnd(at(25)))
        assertEquals(PomodoroEnd(PomodoroPhase.Break, at(30)), running.lastEnd(at(45)))
        assertNull(running.nextEnd(at(30)))
        assertNull(PomodoroTimer.Stopped.nextEnd(start))
        assertNull(PomodoroTimer.Stopped.lastEnd(at(40)))
    }

    @Test fun theCountdownRoundsUpToTheSecond() {
        assertEquals("25:00", countdownLabel(min(25)))
        assertEquals("25:00", countdownLabel(min(25) - Duration.ofMillis(200)))
        assertEquals("24:59", countdownLabel(min(25) - Duration.ofSeconds(1)))
        assertEquals("00:01", countdownLabel(Duration.ofMillis(1)))
        assertEquals("00:00", countdownLabel(Duration.ZERO))
        assertEquals("1:30:00", countdownLabel(min(90)))
        assertEquals("9:05", clockLabel(Instant.parse("2026-11-23T09:05:40Z"), ZoneId.of("UTC")))
    }
}
