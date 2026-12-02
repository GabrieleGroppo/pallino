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

    /** Add, once [first] (a button of the bar) is there. */
    private fun show(state: CaptureState = CaptureState(), data: TestData = TestData(), first: String = "Date: None"): CaptureState {
        rule.setContent { CaptureScreen(data, state, Toaster()) }
        rule.waitUntil(5_000) { rule.onAllNodesWithContentDescription(first).fetchSemanticsNodes().isNotEmpty() }
        return state
    }

    private fun gone(description: String) = rule.onAllNodesWithContentDescription(description).assertCountEquals(0)

    @Test fun aTaskBarOpensItsChoicesAboveItAndAnotherSwitchesThem() {
        val state = show(state = CaptureState().apply { text = TextFieldValue("Call Bob") })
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
        val state = show(state = CaptureState().apply { text = TextFieldValue("Call Bob #home #work") }, first = "Task shortcuts")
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

    @Test fun aNoteHasTheBarOfItsPageWithItsShortcutsFirst() {
        val state = CaptureState().apply {
            isNote = true
            body = TextFieldValue("Ideas", TextRange(5))
        }
        val today = java.time.LocalDate.now().format(com.gabriele.pallino.logic.notes.NOTE_DATE)
        show(state = state, first = "Formatting")
        // the formatting of a note's page, at the bottom with the keyboard down, and no tiles
        gone("More quick toggles")

        // the date is in More, its choices above the bar
        rule.onNodeWithContentDescription("More formatting").performScrollTo().performClick()
        rule.onNodeWithText("Date").performClick()
        rule.onNode(hasText(today) and hasClickAction()).performClick()
        assertEquals("Ideas $today", state.body.text)
        rule.onAllNodes(hasText(today) and hasClickAction()).assertCountEquals(0)
    }

    @Test fun aBookmarkHasItsBarWithTheKeyboardDownToo() {
        val today = java.time.LocalDate.now().format(com.gabriele.pallino.logic.notes.NOTE_DATE)
        show(state = CaptureState().apply { isNote = true; isBookmark = true }, first = "Date: $today")
        rule.onNodeWithContentDescription("Bookmark").assertExists()
        rule.onNodeWithContentDescription("Tags: None").assertExists()
        gone("More quick toggles")
    }

    @Test fun turnedOffInProfileOnlyProjectAndStyleStay() {
        val data = TestData()
        data.store.showShortcutTiles = false
        rule.setContent { CaptureScreen(data, CaptureState().apply { isNote = true; isList = true }, Toaster()) }
        // a list's bar: its style, and no tags
        rule.waitUntil(5_000) { rule.onAllNodesWithContentDescription("Style: Checks").fetchSemanticsNodes().isNotEmpty() }
        gone("Tags: None")
        gone("More quick toggles")
    }

    @Test fun aListTakesItsStyleFromTheChoicesAboveTheBar() {
        val state = CaptureState().apply { isNote = true; isList = true; list = com.gabriele.pallino.ui.notes.ListDraft("- [ ] milk\n- [ ] bread") }
        show(state = state, first = "Style: Checks")
        rule.onNodeWithContentDescription("Style: Checks").performClick()
        rule.onNode(hasText("Numbers") and hasClickAction()).performClick()
        assertEquals("1. milk\n2. bread", state.list.body())
        // a single choice: it closes
        rule.onAllNodes(hasText("Bullets") and hasClickAction()).assertCountEquals(0)
        rule.onNodeWithContentDescription("Style: Numbers").assertExists()
    }

    @Test fun theOrderSetInProfileSaysWhichComeFirstOnTheBar() {
        val data = TestData()
        data.store.quickToggleOrder = QuickToggleOrder(listOf(QuickToggle.Repeat, QuickToggle.Place))
        show(data = data, first = "Repeat: Never")
        fun left(description: String) = rule.onNodeWithContentDescription(description).fetchSemanticsNode().boundsInRoot.left
        assertTrue(left("Repeat: Never") < left("Place: None"))
        assertTrue(left("Place: None") < left("Date: None"))
    }
}
