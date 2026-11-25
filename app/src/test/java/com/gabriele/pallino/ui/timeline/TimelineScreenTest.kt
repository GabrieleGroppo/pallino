package com.gabriele.pallino.ui.timeline

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import com.gabriele.pallino.data.tid
import com.gabriele.pallino.ui.theme.PallinoTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class TimelineScreenTest {
    @get:Rule val rule = createComposeRule()

    private val day = TimelineSamples.day

    @Test fun theDayReadsFromTheTopDown() {
        val actions = mutableListOf<TimelineAction>()
        rule.setContent { PallinoTheme { TimelineScreen(TimelineSamples.state(day.atTime(11, 40)), actions::add, onNav = {}) } }
        rule.onNodeWithText("Today").assertExists()
        rule.onNodeWithText("Wed 25 Nov · 10 to do, 1 done · 7 h 5 min planned").assertExists()
        // why each task with no time is today's
        rule.onNodeWithText("Overdue · Mon 23 Nov").assertExists()
        rule.onNodeWithText("Deadline today, 5:00 PM").assertExists()
        // the time it is, the free time left before lunch, and two tasks at once
        rule.onNodeWithContentDescription("Now, 11:40 AM").assertExists()
        rule.onNodeWithText("1 h 20 min free").assertExists()
        rule.onAllNodesWithText("Overlaps").assertCountEquals(1)
        rule.onNodeWithText("2:30 – 4:30 PM · 2 h").assertExists()
        // ticked as TalkBack does (see TasksFiltersTest), then the next day picked
        rule.onNodeWithContentDescription("Complete: Gym").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithText("26").performClick()
        assertEquals(listOf(TimelineAction.Toggled(tid(7)), TimelineAction.DayPicked(day.plusDays(1))), actions)
    }

    @Test fun aTaskGoingOnFillsUpAndSaysWhatIsLeft() {
        rule.setContent { PallinoTheme { TimelineScreen(TimelineSamples.state(day.atTime(9, 40)), {}, onNav = {}) } }
        rule.onNodeWithText("Now · 50 min left").assertExists()
        rule.onNodeWithContentDescription("In progress. Complete: Write chapter 3").assertExists()
        // inside a task, the time it is needs no line of its own
        rule.onNodeWithContentDescription("Now, 9:40 AM").assertDoesNotExist()
    }

    @Test fun anotherDayHasNoNowNorWhatIsLeftBehind() {
        rule.setContent { PallinoTheme { TimelineScreen(TimelineSamples.state(day.atTime(11, 40), day.plusDays(1)), {}, onNav = {}) } }
        rule.onNodeWithText("Tomorrow").assertExists()
        rule.onNodeWithText("Board meeting").assertExists()
        rule.onNodeWithText("Pay the rent").assertDoesNotExist()
        rule.onNodeWithContentDescription("Now, 11:40 AM").assertDoesNotExist()
    }

    @Test fun anEmptyDaySaysHowToFillIt() {
        rule.setContent { PallinoTheme { TimelineScreen(TimelineSamples.state(day.atTime(11, 40), day.plusDays(4)), {}, onNav = {}) } }
        rule.onNodeWithText("Nothing to do on this day.", substring = true).assertExists()
        rule.onNodeWithText("Nothing planned", substring = true).assertExists()
    }
}
