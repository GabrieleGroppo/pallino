package com.gabriele.pallino.ui.capture

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.gabriele.pallino.data.TestData
import com.gabriele.pallino.data.settings.QuickToggle
import com.gabriele.pallino.data.settings.QuickToggleOrder
import com.gabriele.pallino.ui.CaptureScreen
import com.gabriele.pallino.ui.Toaster
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class AddShortcutsScreenTest {
    @get:Rule val rule = createComposeRule()

    /** A task has tiles only with the bar above the keyboard off (Profile → Quick toggles); a note has them anyway. */
    private fun withoutKeyboardBar() = TestData().apply { store.showKeyboardBar = false }

    /** Add, once [first] (a tile of the first row) is there. */
    private fun show(state: CaptureState = CaptureState(), data: TestData = withoutKeyboardBar(), first: String = "Date: None"): CaptureState {
        rule.setContent { CaptureScreen(data, state, Toaster()) }
        rule.waitUntil(5_000) { rule.onAllNodesWithContentDescription(first).fetchSemanticsNodes().isNotEmpty() }
        return state
    }

    /** The field of a sheet, by what it says while empty (the task's own field is there too). */
    private fun field(placeholder: String) = rule.onNode(hasSetTextAction() and hasText(placeholder))

    private fun gone(description: String) = rule.onAllNodesWithContentDescription(description).assertCountEquals(0)

    @Test fun aTaskBarOpensItsChoicesAboveItAndAnotherSwitchesThem() {
        val state = show(state = CaptureState().apply { text = TextFieldValue("Call Bob") }, data = TestData())
        // the bar it has over the keyboard, at the bottom with the keyboard down: no tiles
        rule.onNodeWithContentDescription("Task shortcuts").assertExists()
        gone("More quick toggles")

        // one choice: it is written, and the choices close
        rule.onNodeWithContentDescription("Priority: None").performClick()
        rule.onNodeWithText("!! High").performClick()
        assertEquals("Call Bob !!", state.text.text)
        rule.onAllNodesWithText("!!! Urgent").assertCountEquals(0)

        // a day, then a time: Date stays open; Priority takes its place, and its button closes it again
        rule.onNodeWithContentDescription("Date: None").performClick()
        rule.onNodeWithText("Tomorrow").performClick()
        assertEquals("Call Bob !! tomorrow", state.text.text)
        rule.onNodeWithText("Today").assertExists()
        rule.onNodeWithContentDescription("Priority: !! High").performClick()
        rule.onAllNodesWithText("Today").assertCountEquals(0)
        rule.onNodeWithText("!!! Urgent").assertExists()
        rule.onNodeWithContentDescription("Priority: !! High").performClick()
        rule.onAllNodesWithText("!!! Urgent").assertCountEquals(0)

        // Remove takes it away
        rule.onNodeWithContentDescription("Priority: !! High").performClick()
        rule.onNodeWithText("Remove").performClick()
        assertEquals("Call Bob tomorrow", state.text.text)

        rule.onNodeWithContentDescription("Repeat: Never").performScrollTo().performClick()
        rule.onNodeWithText("Every week").performClick()
        assertEquals("Call Bob tomorrow every week", state.text.text)
        rule.onAllNodesWithText("Every month").assertCountEquals(0)
    }

    @Test fun tagsStayOpenForMore() {
        val state = show(state = CaptureState().apply { text = TextFieldValue("Call Bob #home #work") }, data = TestData(), first = "Task shortcuts")
        // a chip, not the tags shown under the text
        fun chip(label: String) = rule.onNode(hasText(label) and hasClickAction())
        rule.onNodeWithContentDescription("Tags:", substring = true).performScrollTo().performClick()
        chip("#home").performClick()
        assertEquals("Call Bob #work", state.text.text)
        chip("#work").performClick()
        assertEquals("Call Bob", state.text.text)
        chip("Done").performClick()
        rule.onAllNodes(hasText("#work") and hasClickAction()).assertCountEquals(0)
    }

    @Test fun theFirstRowShowsAndTheOthersComeUpWhenPulled() {
        val state = show()
        // the test space has no projects: Date and Priority are the first row
        rule.onNodeWithContentDescription("Date: None").assertExists()
        rule.onNodeWithContentDescription("Priority: None").assertExists()
        gone("Reminder: None")
        gone("Repeat: Never")

        rule.onNodeWithContentDescription("More quick toggles").performTouchInput { swipeUp() }
        rule.onNodeWithContentDescription("Reminder: None").assertExists()
        rule.onNodeWithContentDescription("Repeat: Never").assertExists()
        assertTrue(state.moreTiles)

        rule.onNodeWithContentDescription("More quick toggles").performTouchInput { swipeDown() }
        gone("Reminder: None")
        assertFalse(state.moreTiles)

        // the handle opens them with a tap too (TalkBack)
        rule.onNodeWithContentDescription("More quick toggles").performClick()
        rule.onNodeWithContentDescription("Repeat: Never").assertExists()
    }

    @Test fun aSheetWritesTheShortcutInTheTask() {
        val state = show(state = CaptureState().apply { text = TextFieldValue("Call Bob") })
        rule.onNodeWithContentDescription("Date: None").performClick()
        rule.onNodeWithText("Tomorrow").performClick()
        assertEquals("Call Bob tomorrow", state.text.text)
        rule.onNodeWithText("Done").performClick()
        rule.onNodeWithContentDescription("Date: Tomorrow").assertExists()

        rule.onNodeWithContentDescription("Priority: None").performClick()
        rule.onNodeWithText("!!! Urgent").performClick()
        assertEquals("Call Bob tomorrow !!!", state.text.text)
        rule.onNodeWithContentDescription("Priority: !!! Urgent").assertExists()

        // typed where no choice fits; what can't be read is said, and nothing is written
        rule.onNodeWithContentDescription("More quick toggles").performClick()
        rule.onNodeWithContentDescription("Duration: None").performClick()
        field("45m, 1h30…").performTextInput("soon")
        field("soon").performImeAction()
        rule.onNodeWithText("Not a duration").assertExists()
        assertEquals("Call Bob tomorrow !!!", state.text.text)
    }

    @Test fun aNoteTakesATagAndAToDo() {
        val state = CaptureState().apply {
            isNote = true
            body = TextFieldValue("Ideas", TextRange(5))
        }
        show(state = state, first = "Tags: None")
        rule.onNodeWithContentDescription("Tags: None").performClick()
        field("New tag").performTextInput("thesis work")
        field("thesis work").performImeAction()
        assertEquals("Ideas\n\n#thesis-work", state.body.text)
        rule.onNodeWithText("Done").performClick()

        state.body = TextFieldValue("Ideas", TextRange(5))
        rule.onNodeWithContentDescription("More quick toggles").performClick()
        rule.onNodeWithContentDescription("To-do: - [ ]").performClick()
        assertEquals("Ideas\n- [ ] ", state.body.text)
        assertEquals(TextRange(12), state.body.selection)
    }

    @Test fun turnedOffInProfileOnlyProjectAndStyleStay() {
        val data = TestData()
        data.store.showShortcutTiles = false
        rule.setContent { CaptureScreen(data, CaptureState().apply { isNote = true; isList = true }, Toaster()) }
        // a list's bar: its style, and no tags
        rule.waitUntil(5_000) { rule.onAllNodesWithContentDescription("Checks: switch to bullets").fetchSemanticsNodes().isNotEmpty() }
        gone("Tags: None")
        gone("More quick toggles")
    }

    @Test fun theOrderSetInProfileSaysWhichComeFirst() {
        val data = withoutKeyboardBar()
        data.store.quickToggleOrder = QuickToggleOrder(listOf(QuickToggle.Repeat, QuickToggle.Place))
        show(data = data, first = "Repeat: Never")
        rule.onNodeWithContentDescription("Place: None").assertExists()
        gone("Date: None")
        rule.onNodeWithContentDescription("More quick toggles").performClick()
        rule.onNodeWithContentDescription("Date: None").assertExists()
    }
}
