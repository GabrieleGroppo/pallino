package com.gabriele.pallino.ui

import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.NoteType
import com.gabriele.pallino.data.TestData
import com.gabriele.pallino.data.sid
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Selecting notes from their cards, and what the bar that replaces the navigation does to them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class NotesSelectionScreenTest {
    @get:Rule val rule = createComposeRule()

    private val data = TestData()
    private val toaster = Toaster()
    private var opened = 0
    private val alpha = data.store.addNote(Note(NoteId(""), sid(0), "Alpha", "Text"))
    private val beta = data.store.addNote(Note(NoteId(""), sid(0), "Beta", "Text"))
    private val gamma = data.store.addNote(Note(NoteId(""), sid(0), "Gamma", "Text"))

    private fun show(archive: Boolean = false, templates: Boolean = false) = rule.setContent {
        ShowMessages(data.container, toaster)
        NotesScreen(data, onNav = {}, onOpenNote = { opened++ }, archive = archive, templates = templates)
    }

    /** A card, found by the note's name: it isn't shown over the text, it is what TalkBack calls the card. */
    private fun longPress(name: String) = rule.onNodeWithContentDescription(name).performTouchInput { longClick() }

    @Test fun aLongPressStartsSelectingAndThenATapSelects() {
        show()
        longPress("Alpha")
        rule.onNodeWithText("1 selected").assertExists()
        rule.onNodeWithContentDescription("Alpha").assertIsSelected()
        rule.onNodeWithContentDescription("Beta").assertIsNotSelected()
        rule.onNodeWithContentDescription("Beta").performClick()
        rule.onNodeWithText("2 selected").assertExists()
        rule.onNodeWithContentDescription("Alpha").performClick()
        rule.onNodeWithText("1 selected").assertExists()
        assertEquals(0, opened)
    }

    @Test fun theBarTakesTheNavigationsPlaceUntilTheSelectionEnds() {
        show()
        rule.onNode(isSelectable() and hasText("Timeline")).assertExists()
        longPress("Alpha")
        rule.onAllNodes(isSelectable() and hasText("Timeline")).assertCountEquals(0)
        rule.onAllNodesWithContentDescription("More: import, templates, archive").assertCountEquals(0)
        rule.onNodeWithContentDescription("Clear selection").performClick()
        rule.onNode(isSelectable() and hasText("Timeline")).assertExists()
        rule.onAllNodesWithText("1 selected").assertCountEquals(0)
        rule.onNodeWithContentDescription("Alpha").performClick()
        assertEquals(1, opened)
    }

    @Test fun aLongPressOnAnotherCardWhileSelectingAddsIt() {
        show()
        longPress("Alpha")
        longPress("Gamma")
        rule.onNodeWithText("2 selected").assertExists()
    }

    @Test fun theSelectedGoToTheArchiveWithUndo() {
        show()
        longPress("Alpha")
        rule.onNodeWithContentDescription("Beta").performClick()
        rule.onNodeWithContentDescription("Archive").performClick()
        rule.waitForIdle()
        assertTrue(data.store.note(alpha.id)!!.archived && data.store.note(beta.id)!!.archived)
        assertFalse(data.store.note(gamma.id)!!.archived)
        rule.onAllNodesWithContentDescription("Alpha").assertCountEquals(0)
        rule.onNode(isSelectable() and hasText("Timeline")).assertExists()
        assertEquals("2 notes archived", toaster.message)
        toaster.action!!.second() // Undo
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Alpha").assertExists()
        assertFalse(data.store.note(alpha.id)!!.archived)
    }

    @Test fun inTheArchiveTheBarPutsThemBack() {
        data.store.archiveNotes(listOf(alpha.id, beta.id))
        show(archive = true)
        longPress("Alpha")
        rule.onNodeWithContentDescription("Unarchive").performClick()
        rule.waitForIdle()
        assertFalse(data.store.note(alpha.id)!!.archived)
        assertTrue(data.store.note(beta.id)!!.archived)
        assertEquals("1 note back in Notes", toaster.message)
    }

    @Test fun deletingAsksFirstAndGoesToTheTrashWithUndo() {
        show()
        longPress("Alpha")
        rule.onNodeWithContentDescription("Beta").performClick()
        rule.onNodeWithContentDescription("Delete").performClick()
        rule.onNodeWithText("Delete 2 notes?").assertExists()
        rule.onNodeWithText("Cancel").performClick()
        rule.onNodeWithText("2 selected").assertExists()
        assertEquals(3, data.store.notes.size)

        rule.onNodeWithContentDescription("Delete").performClick()
        rule.onNodeWithText("Delete").performClick()
        rule.waitForIdle()
        assertEquals(listOf("Gamma"), data.store.notes.map { it.title })
        assertEquals(2, data.store.trash.size)
        assertEquals("2 notes deleted", toaster.message)
        rule.onNode(isSelectable() and hasText("Timeline")).assertExists()
        toaster.action!!.second() // Undo
        rule.waitForIdle()
        assertEquals(3, data.store.notes.size)
        assertTrue(data.store.trash.isEmpty())
        assertEquals("Put back", toaster.message)
    }

    @Test fun templatesAreNotSelected() {
        data.store.addNote(Note(NoteId(""), sid(0), "Weekly", "Text", type = NoteType.Template))
        show(templates = true)
        longPress("Weekly")
        rule.onAllNodesWithText("1 selected").assertCountEquals(0)
        assertEquals(1, opened) // as a tap, as ever
    }
}
