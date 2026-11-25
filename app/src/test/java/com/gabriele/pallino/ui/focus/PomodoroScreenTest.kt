package com.gabriele.pallino.ui.focus

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.gabriele.pallino.data.FakeSettingsRepository
import com.gabriele.pallino.data.TestData
import com.gabriele.pallino.data.focus.FakePomodoroRepository
import com.gabriele.pallino.data.focus.PomodoroTimer
import com.gabriele.pallino.data.settings.PomodoroLengths
import com.gabriele.pallino.logic.focus.PomodoroPhase
import com.gabriele.pallino.ui.FocusScreen
import com.gabriele.pallino.ui.Toaster
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class PomodoroScreenTest {
    @get:Rule val rule = createComposeRule()

    private val actions = mutableListOf<PomodoroAction>()
    private val idle = PomodoroUiState(isLoading = false, lengths = PomodoroLengths(25, 5))

    @Test fun withNoneGoingTheLengthsAreSetAndStartStartsIt() {
        rule.setContent { PomodoroScreen(idle, { actions += it }, onBack = {}) }
        rule.onNodeWithText("25:00").assertExists()
        rule.onNodeWithText("Then a 5 min break").assertExists()
        rule.onNodeWithText("25 min").assertExists()
        rule.onNodeWithText("5 min").assertExists()
        rule.onNodeWithContentDescription("Longer focus").performClick()
        rule.onNodeWithContentDescription("Shorter break").performClick()
        rule.onNodeWithText("Start").performClick()
        assertEquals(listOf(PomodoroAction.FocusChanged(1), PomodoroAction.BreakChanged(-1), PomodoroAction.Start), actions)
    }

    @Test fun whileOneGoesItIsPausedSkippedOrStoppedAndTheLengthsWait() {
        val going = idle.copy(
            phase = PomodoroPhase.Focus, left = Duration.ofSeconds(14 * 60 + 59), running = true, endsAt = LocalTime.of(9, 25),
        )
        rule.setContent { PomodoroScreen(going, { actions += it }, onBack = {}) }
        rule.onNodeWithText("14:59").assertExists()
        rule.onNodeWithText("Break at 9:25").assertExists()
        rule.onNodeWithContentDescription("Longer focus").assertIsNotEnabled()
        rule.onNodeWithText("Pause").performClick()
        rule.onNodeWithContentDescription("Skip to the break").performClick()
        rule.onNodeWithContentDescription("Stop the pomodoro").performClick()
        assertEquals(listOf(PomodoroAction.Pause, PomodoroAction.Skip, PomodoroAction.Stop), actions)
    }

    @Test fun pausedInTheBreakItResumes() {
        val paused = idle.copy(phase = PomodoroPhase.Break, left = Duration.ofMinutes(3), length = Duration.ofMinutes(5))
        rule.setContent { PomodoroScreen(paused, { actions += it }, onBack = {}) }
        rule.onNodeWithText("Paused").assertExists()
        rule.onNodeWithContentDescription("Skip the break").assertExists()
        rule.onNodeWithText("Resume").performClick()
        assertEquals(listOf(PomodoroAction.Resume), actions)
    }

    @Test fun aWarningSaysWhyTheEndWontRing() {
        var fixed = 0
        rule.setContent { PomodoroScreen(idle, { actions += it }, onBack = {}, warning = PomodoroWarning.Notifications, onFixWarning = { fixed++ }) }
        rule.onNodeWithText("Notifications are off: the end won't ring").performClick()
        assertEquals(1, fixed)
    }

    @Test fun theTomatoOnFocusOpensThePageAndShowsWhatIsLeft() {
        val start = Instant.parse("2026-11-23T09:00:00Z")
        val pomodoro = FakePomodoroRepository()
        val model = PomodoroViewModel(FakeSettingsRepository(), pomodoro, Clock.fixed(start + Duration.ofMinutes(10), ZoneOffset.UTC))
        var opened = 0
        rule.setContent { FocusScreen(TestData(), Toaster(), onNav = {}, pomodoro = model, onOpenPomodoro = { opened++ }) }
        rule.onNodeWithContentDescription("Pomodoro").performClick()
        assertEquals(1, opened)
        pomodoro.timer.value = PomodoroTimer.Running(start, PomodoroLengths(25, 5))
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Pomodoro: 15:00 of the focus left").performClick()
        assertEquals(2, opened)
    }
}
