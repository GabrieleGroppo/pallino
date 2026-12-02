package com.gabriele.pallino.ui.notes

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.TestData
import com.gabriele.pallino.data.notes.NoteMode
import com.gabriele.pallino.ui.NoteDetailScreen
import com.gabriele.pallino.ui.Toaster
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A note's menu has one View row, saying how the note is shown, and the three ways (Preview, Live, Markdown) open in
 * the menu's place from it: the menu stays short.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class NoteViewMenuScreenTest {
    @get:Rule val rule = createComposeRule()

    private val data = TestData()

    private fun open(): Note {
        val note = data.store.addNote(Note(NoteId.new(), data.store.spaces.first().id, "Thesis", "Notes on the thesis."))
        rule.setContent { NoteDetailScreen(data, note.id, Toaster(), onBack = {}) }
        return note
    }

    private fun menu() = rule.onNodeWithContentDescription("More: export, delete").performClick()

    private fun shown(text: String) = rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    @Test fun theMenuShowsTheViewInUseAndNotTheThreeWays() {
        open()
        menu()
        rule.onNodeWithText("View").assertIsDisplayed()
        // the one in use, under View: a note opens in Live
        rule.onNodeWithText("Live").assertIsDisplayed()
        assertTrue("the ways stay in View", !shown("Preview") && !shown("Markdown rendered as you write"))
        rule.onNodeWithText("Share as Markdown").assertIsDisplayed()
    }

    @Test fun viewOpensTheThreeWaysAndOneIsChosenThere() {
        val note = open()
        menu()
        rule.onNodeWithText("View").performClick()
        rule.onNodeWithText("Preview").assertIsDisplayed()
        rule.onNodeWithText("Markdown rendered as you write").assertIsDisplayed()
        assertTrue("the rest of the menu is out of the way", !shown("Share as Markdown"))
        rule.onNodeWithText("Written as it is").performClick()
        rule.waitForIdle()
        assertEquals(NoteMode(locked = false, writing = NoteMode.Writing.Markdown), data.modes.kept[note.id])
        // the menu, opened again, starts from its rows, with the new way under View
        menu()
        rule.onNodeWithText("Share as Markdown").assertIsDisplayed()
        rule.onNodeWithText("Markdown").assertIsDisplayed()
    }

    @Test fun backInViewGoesToTheMenu() {
        open()
        menu()
        rule.onNodeWithText("View").performClick()
        rule.onNodeWithContentDescription("Back to the menu").performClick()
        rule.onNodeWithText("Share as Markdown").assertIsDisplayed()
        assertTrue(!shown("Preview"))
    }
}
