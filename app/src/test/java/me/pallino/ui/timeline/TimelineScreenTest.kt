package me.pallino.ui.timeline

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import me.pallino.data.TaskId
import me.pallino.data.tid
import me.pallino.ui.menu.SideMenuUiState
import me.pallino.ui.workspace.Workspace
import me.pallino.ui.theme.PallinoTheme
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

    /** What a tap does, as TalkBack says it: "Show Mon 23 Nov", "Show the month". */
    private fun hasClickLabel(label: String) = SemanticsMatcher("tap: $label") { it.config.getOrNull(SemanticsActions.OnClick)?.label == label }

    private val day = TimelineSamples.day
    private val menu = Workspace(SideMenuUiState(), {}, {}, {}, {})

    @Test fun theDayReadsFromTheTopDown() {
        val actions = mutableListOf<TimelineAction>()
        rule.setContent { PallinoTheme { TimelineScreen(TimelineSamples.state(day.atTime(11, 40)), actions::add, onNav = {}, workspace = menu) } }
        // The calendar already shows the day. The bar keeps just the planned time.
        rule.onNodeWithText("7 h 5 min planned").assertExists()
        rule.onNodeWithText("Wed 25 Nov", substring = true).assertDoesNotExist()
        rule.onNodeWithContentDescription("Show all spaces on Timeline").assertDoesNotExist()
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
        rule.setContent { PallinoTheme { TimelineScreen(TimelineSamples.state(day.atTime(9, 40)), {}, onNav = {}, workspace = menu) } }
        rule.onNodeWithText("Now · 50 min left").assertExists()
        rule.onNodeWithContentDescription("In progress. Complete: Write chapter 3").assertExists()
        // inside a task, the time it is needs no line of its own
        rule.onNodeWithContentDescription("Now, 9:40 AM").assertDoesNotExist()
    }

    @Test fun anotherDayHasNoNowNorWhatIsLeftBehind() {
        rule.setContent { PallinoTheme { TimelineScreen(TimelineSamples.state(day.atTime(11, 40), day.plusDays(1)), {}, onNav = {}, workspace = menu) } }
        rule.onNodeWithText("Board meeting").assertExists()
        rule.onNodeWithText("1 h 30 min planned").assertExists()
        rule.onNodeWithText("Pay the rent").assertDoesNotExist()
        rule.onNodeWithContentDescription("Now, 11:40 AM").assertDoesNotExist()
    }

    @Test fun thePathIsAtTheTopSearchAtTheBottomAndThereIsNoAdd() {
        val done = mutableListOf<String>()
        rule.setContent {
            PallinoTheme {
                TimelineScreen(
                    TimelineSamples.state(day.atTime(11, 40)), {}, onNav = {},
                    workspace = Workspace(SideMenuUiState(), { done += "go $it" }, { done += "search" }, { done += "add" }, { done += "profile" }),
                )
            }
        }
        rule.onNodeWithContentDescription("Home").performClick()
        rule.onNodeWithText("Search").performClick() // in the bar at the bottom
        rule.onNodeWithContentDescription("Profile").performClick()
        assertEquals(listOf("go Home", "search", "profile"), done)
        rule.onNodeWithContentDescription("Add").assertDoesNotExist()
    }

    @Test fun theOtherSpacesTakeTheirTimeButCannotBeTicked() {
        val opened = mutableListOf<TaskId>()
        rule.setContent {
            PallinoTheme {
                TimelineScreen(
                    TimelineSamples.state(day.atTime(11, 40), space = TimelineSamples.university), {}, onNav = {}, onOpenTask = opened::add, workspace = menu,
                )
            }
        }
        // the header says the space
        rule.onAllNodesWithText("University").onFirst().assertExists()
        rule.onNodeWithContentDescription("In progress. Complete: Write chapter 3").assertExists()
        rule.onNodeWithText("Pay the rent").assertDoesNotExist()
        // lunch is there, with the free time before it, and opens; it has no ring
        rule.onNodeWithText("1 h 20 min free").assertExists()
        rule.onNodeWithContentDescription("Complete: Lunch with Marta").assertDoesNotExist()
        rule.onNodeWithText("Lunch with Marta").performScrollTo().performClick()
        assertEquals(listOf(tid(4)), opened)
    }

    @Test fun aSpaceWithNothingToDoSaysSoOverTheOthersBlocks() {
        rule.setContent {
            PallinoTheme { TimelineScreen(TimelineSamples.state(day.atTime(11, 40), day.plusDays(1), TimelineSamples.university), {}, onNav = {}, workspace = menu) }
        }
        rule.onNodeWithText("Nothing to do in University on this day.").assertExists()
        rule.onNodeWithText("Board meeting").assertExists()
        rule.onNodeWithText("Groceries").assertDoesNotExist()
    }

    @Test fun theSpaceDotsOfLabsPickTheSpace() {
        val actions = mutableListOf<TimelineAction>()
        var dots by mutableStateOf(false)
        rule.setContent {
            PallinoTheme {
                TimelineScreen(TimelineSamples.state(day.atTime(11, 40), space = TimelineSamples.personal).copy(spaceDots = dots), actions::add, onNav = {}, workspace = menu)
            }
        }
        rule.onAllNodes(hasContentDescription("Space:", substring = true)).assertCountEquals(0)
        dots = true
        rule.onNodeWithContentDescription("Space: Personal, 2 of 3. Tap or slide to change.").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(listOf(TimelineAction.SpacePicked(TimelineSamples.rotaract.id)), actions)
    }

    @Test fun anEmptyDaySaysHowToFillIt() {
        rule.setContent { PallinoTheme { TimelineScreen(TimelineSamples.state(day.atTime(11, 40), day.plusDays(4)), {}, onNav = {}, workspace = menu) } }
        rule.onNodeWithText("Nothing to do on this day.", substring = true).assertExists()
    }

    @Test fun theEventsOfTheCalendarsAreOnTheLineAndAllDayOnesAbove() {
        rule.setContent { PallinoTheme { TimelineScreen(TimelineSamples.state(day.atTime(11, 40), events = TimelineSamples.events), {}, onNav = {}, workspace = menu) } }
        rule.onNodeWithText("All day").assertExists()
        rule.onNodeWithText("University closed").assertExists()
        rule.onNodeWithText("Work · Until Thu 26 Nov").assertExists()
        rule.onNodeWithText("Seminar on graphs").performScrollTo()
        rule.onNodeWithText("4:00 – 5:30 PM · 1 h 30 min").assertExists()
        rule.onNodeWithText("Room B2").assertExists()
        // nothing to tick on an event
        rule.onNodeWithContentDescription("Complete: Seminar on graphs").assertDoesNotExist()
    }

    @Test fun aDayWithOnlyEventsHasNothingToDoButNoHint() {
        rule.setContent {
            PallinoTheme { TimelineScreen(TimelineSamples.state(day.atTime(11, 40), day.plusDays(1), TimelineSamples.university, TimelineSamples.events), {}, onNav = {}, workspace = menu) }
        }
        rule.onNodeWithText("Nothing to do in University on this day.").assertExists()
        rule.onNodeWithText("University closed").assertExists()
    }

    @Test fun theWeekGoesBackAndAheadAndItsHandleOpensTheMonth() {
        val picked = mutableListOf<java.time.LocalDate>()
        var shown by mutableStateOf(day)
        rule.setContent {
            PallinoTheme {
                TimelineScreen(
                    TimelineSamples.state(day.atTime(11, 40), shown),
                    { if (it is TimelineAction.DayPicked) { picked += it.day; shown = it.day } }, onNav = {}, workspace = menu,
                )
            }
        }
        // the week from Monday: the days before today are there too
        rule.onNode(hasClickLabel("Show Mon 23 Nov")).performClick()
        assertEquals(day.minusDays(2), picked.last())
        // away from today, Today in the bar at the top goes back to it, and is gone there
        rule.onNode(hasClickLabel("Go to today")).performClick()
        assertEquals(day, picked.last())
        rule.onNode(hasClickLabel("Go to today")).assertDoesNotExist()
        // a swipe to the right shows the week before; today out of sight, Today is back, though today is still shown
        rule.onNode(hasClickLabel("Show Mon 23 Nov")).performTouchInput { swipeRight(startX = centerX, endX = centerX + width * 5, durationMillis = 300) }
        rule.onNode(hasClickLabel("Show Mon 16 Nov")).assertExists()
        rule.onNode(hasClickLabel("Go to today")).assertExists()
        // the handle, pulled down, opens the month: back to October with its arrow, and a day of it
        rule.onNode(hasClickLabel("Show the month")).performTouchInput { swipeDown(startY = centerY, endY = centerY + 300f) }
        rule.onNodeWithText("November 2026").assertExists()
        rule.onNodeWithContentDescription("Previous month").performClick()
        rule.onNodeWithText("October 2026").assertExists()
        rule.onNode(hasClickLabel("Show Thu 15 Oct")).performClick()
        assertEquals(java.time.LocalDate.of(2026, 10, 15), picked.last())
        // the month stays open, to look at another day
        rule.onNodeWithText("October 2026").assertExists()
        rule.onNode(hasClickLabel("Show Tue 20 Oct")).performClick()
        assertEquals(java.time.LocalDate.of(2026, 10, 20), picked.last())
        rule.onNodeWithText("October 2026").assertExists()
        // the handle pushed up closes it, on that day's week
        rule.onNode(hasClickLabel("Show the week")).performTouchInput { swipeUp(startY = centerY, endY = centerY - 300f) }
        rule.onNodeWithText("October 2026").assertDoesNotExist()
        rule.onNode(hasClickLabel("Show Mon 19 Oct")).assertExists()
        // and a tap on the handle opens it again, on the day shown
        rule.onNode(hasClickLabel("Show the month")).performClick()
        rule.onNodeWithText("October 2026").assertExists()
        // Today, with the month open, goes to today's month and shows today
        rule.onNode(hasClickLabel("Go to today")).performClick()
        rule.onNodeWithText("November 2026").assertExists()
        assertEquals(day, picked.last())
        rule.onNode(hasClickLabel("Show the week")).performClick()
        rule.onNodeWithText("November 2026").assertDoesNotExist()
    }
}
