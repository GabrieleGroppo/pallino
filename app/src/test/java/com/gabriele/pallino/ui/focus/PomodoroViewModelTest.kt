package com.gabriele.pallino.ui.focus

import androidx.lifecycle.ViewModelStore
import com.gabriele.pallino.data.FakeSettingsRepository
import com.gabriele.pallino.data.focus.FakePomodoroRepository
import com.gabriele.pallino.data.focus.PomodoroTimer
import com.gabriele.pallino.data.settings.PomodoroLengths
import com.gabriele.pallino.logic.focus.PomodoroPhase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class PomodoroViewModelTest {
    private val models = ViewModelStore()
    @Before fun setMain() { Dispatchers.setMain(StandardTestDispatcher()) }
    @After fun cleanUp() { models.clear(); Dispatchers.resetMain() }

    /** A clock the test moves on, with the coroutines' time. */
    private class TestClock(var now: Instant) : Clock() {
        override fun instant() = now
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId?) = this
    }

    private val start = Instant.parse("2026-11-23T09:00:00Z")
    private val clock = TestClock(start)
    private val settings = FakeSettingsRepository()
    private val pomodoro = FakePomodoroRepository()

    private fun TestScope.model(): PomodoroViewModel {
        val model = PomodoroViewModel(settings, pomodoro, clock)
        models.put("pomodoro", model)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect {} }
        runCurrent()
        return model
    }

    private fun TestScope.act(model: PomodoroViewModel, action: PomodoroAction) {
        model.onAction(action)
        runCurrent()
    }

    /** [seconds] go by, on the clock and for the coroutines. */
    private fun TestScope.wait(seconds: Long) {
        repeat(seconds.toInt()) {
            clock.now += Duration.ofSeconds(1)
            advanceTimeBy(1_000)
        }
        runCurrent()
    }

    @Test fun withNoneGoingThePageOffersTheWholeFocusSet() = runTest {
        settings.settings.value = settings.settings.value.copy(pomodoro = PomodoroLengths(50, 10))
        val state = model().uiState.value
        assertFalse(state.isLoading)
        assertNull(state.phase)
        assertEquals(Duration.ofMinutes(50), state.left)
        assertEquals(0f, state.progress)
        assertEquals(PomodoroLengths(50, 10), state.lengths)
    }

    @Test fun theLengthsChangeByStepsAndStartTheNextPomodoro() = runTest {
        val model = model()
        act(model, PomodoroAction.FocusChanged(1))
        act(model, PomodoroAction.BreakChanged(-1))
        assertEquals(PomodoroLengths(30, 4), settings.settings.value.pomodoro)
        assertEquals(Duration.ofMinutes(30), model.uiState.value.left)
        act(model, PomodoroAction.Start)
        assertEquals(PomodoroTimer.Running(start, PomodoroLengths(30, 4)), pomodoro.timer.value)
    }

    @Test fun startedItCountsDownEachSecondThenTheBreakFollows() = runTest {
        settings.settings.value = settings.settings.value.copy(pomodoro = PomodoroLengths(5, 1))
        val model = model()
        act(model, PomodoroAction.Start)
        model.uiState.value.let {
            assertEquals(PomodoroPhase.Focus, it.phase)
            assertTrue(it.running)
            assertEquals(Duration.ofMinutes(5), it.left)
            assertEquals(LocalTime.of(9, 5), it.endsAt)
        }
        wait(1)
        assertEquals(Duration.ofSeconds(299), model.uiState.value.left)
        wait(299)
        model.uiState.value.let {
            assertEquals(PomodoroPhase.Break, it.phase)
            assertEquals(Duration.ofMinutes(1), it.left)
            assertEquals(0f, it.progress)
            assertEquals(LocalTime.of(9, 6), it.endsAt)
        }
        wait(30)
        assertEquals(0.5f, model.uiState.value.progress)
        wait(30)
        // the break is over: ready for the next one
        assertNull(model.uiState.value.phase)
        assertEquals(Duration.ofMinutes(5), model.uiState.value.left)
    }

    @Test fun pausedItHoldsThenGoesOnFromThere() = runTest {
        val model = model()
        act(model, PomodoroAction.Start)
        wait(60)
        act(model, PomodoroAction.Pause)
        wait(600)
        model.uiState.value.let {
            assertFalse(it.running)
            assertNull(it.endsAt)
            assertEquals(Duration.ofMinutes(24), it.left)
        }
        act(model, PomodoroAction.Resume)
        assertTrue(model.uiState.value.running)
        assertEquals(LocalTime.of(9, 35), model.uiState.value.endsAt)
    }

    @Test fun skipAndStop() = runTest {
        val model = model()
        act(model, PomodoroAction.Start)
        wait(10)
        act(model, PomodoroAction.Skip)
        assertEquals(PomodoroPhase.Break, model.uiState.value.phase)
        assertEquals(Duration.ofMinutes(5), model.uiState.value.left)
        act(model, PomodoroAction.Stop)
        assertEquals(PomodoroTimer.Stopped, pomodoro.timer.value)
        assertNull(model.uiState.value.phase)
    }

    @Test fun aPomodoroStartedBeforeThePageOpenedIsShownWhereItIs() = runTest {
        // started 10 minutes ago, while the app was closed
        pomodoro.timer.value = PomodoroTimer.Running(start - Duration.ofMinutes(10), PomodoroLengths())
        val state = model().uiState.value
        assertEquals(PomodoroPhase.Focus, state.phase)
        assertEquals(Duration.ofMinutes(15), state.left)
        assertEquals(0.4f, state.progress, 0.0001f)
    }
}
