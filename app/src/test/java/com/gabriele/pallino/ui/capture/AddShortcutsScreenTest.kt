package com.gabriele.pallino.ui.capture

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.gabriele.pallino.data.TestData
import com.gabriele.pallino.data.settings.QuickToggle
import com.gabriele.pallino.data.settings.QuickToggleOrder
import com.gabriele.pallino.logic.TaskParse
import com.gabriele.pallino.ui.CaptureScreen
import com.gabriele.pallino.ui.Toaster
import com.gabriele.pallino.ui.theme.NeutralHeader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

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

    /** A row of the menu a tile opened (its tile may say the same). */
    private fun menuItem(label: String) = rule.onNode(hasText(label) and hasAnyAncestor(isPopup()))

    @Test fun aTaskHasItsBarAtTheBottomWithTheKeyboardDown() {
        val state = show(state = CaptureState().apply { text = TextFieldValue("Call Bob") }, data = TestData())
        // the bar it has over the keyboard, not the tiles
        rule.onNodeWithContentDescription("Task shortcuts").assertExists()
        gone("More quick toggles")

        rule.onNodeWithContentDescription("Priority: None").performClick()
        menuItem("!! High").performClick()
        assertEquals("Call Bob !!", state.text.text)

        // with the keyboard down, its sheet comes up at once
        rule.onNodeWithContentDescription("Date: None").performClick()
        rule.onNodeWithText("Tomorrow").performClick()
        assertEquals("Call Bob !! tomorrow", state.text.text)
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

    @Test fun overTheKeyboardPriorityAndRepeatAreAMenuAndTheTilesKeepTheirSheet() {
        val state = CaptureState().apply { text = TextFieldValue("Water plants") }
        val opened = mutableListOf<Shortcut>()
        val space = TestData().store.spaces.first()
        val ui = CaptureUiState(isLoading = false, spaces = listOf(space), space = space)
        rule.setContent {
            val tiles = shortcutTiles(AddMode.Task, TaskParse(state.text.text, emptyList()), state, ui, LocalDate.now(), open = { opened += it }, startTodo = {})
            val two = listOf(tiles.getValue(QuickToggle.Priority), tiles.getValue(QuickToggle.Repeat))
            Column {
                TaskBar(two, NeutralHeader, canUndo = false, canRedo = false, onUndo = {}, onRedo = {})
                // the same, as tiles with the keyboard down
                TilePanel(two, space, expanded = false, onExpanded = {})
            }
        }
        // the bar's button and the tile say the same: the bar comes first
        fun bar(description: String) = rule.onAllNodesWithContentDescription(description)[0]
        fun tile(description: String) = rule.onAllNodesWithContentDescription(description)[1]

        bar("Priority: None").performClick()
        menuItem("!! High").performClick()
        assertEquals("Water plants !!", state.text.text)
        bar("Priority: !! High").performClick()
        menuItem("No priority").performClick()
        assertEquals("Water plants", state.text.text)

        bar("Repeat: Never").performClick()
        menuItem("Every week").performClick()
        assertEquals("Water plants every week", state.text.text)
        bar("Repeat: Every week").performClick()
        menuItem("Never").performClick()
        assertEquals("Water plants", state.text.text)
        assertEquals(emptyList<Shortcut>(), opened)

        // with the keyboard down, a tile opens its sheet
        tile("Priority: None").performClick()
        tile("Repeat: Never").performClick()
        assertEquals(listOf(Shortcut.Priority, Shortcut.Repeat), opened)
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
        rule.waitUntil(5_000) { rule.onAllNodesWithContentDescription("Style: Checks").fetchSemanticsNodes().isNotEmpty() }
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
