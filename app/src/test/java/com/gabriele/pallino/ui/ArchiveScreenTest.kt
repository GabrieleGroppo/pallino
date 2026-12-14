package com.gabriele.pallino.ui

import com.gabriele.pallino.data.demoData
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.gabriele.pallino.data.NOTE_ALGO
import com.gabriele.pallino.data.NOTE_THESIS
import com.gabriele.pallino.data.demoStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The archive as you use it: out of Notes, in the Archive, and the buttons on a note's page. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class ArchiveScreenTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun anArchivedNoteIsInTheArchiveNotInNotes() {
        val data = demoData()
        data.store.archiveNote(NOTE_ALGO)
        var archive by mutableStateOf(false)
        var opened = 0
        rule.setContent {
            NotesScreen(data, onNav = {}, onOpenNote = {}, archive = archive, onOpenArchive = { opened++ }, onBack = { archive = false })
        }
        rule.onAllNodesWithContentDescription("Algorithms – midterm topics").assertCountEquals(0)
        rule.onNodeWithContentDescription("Thesis ideas").assertExists()
        rule.onNodeWithContentDescription("More: import, templates, archive").performClick()
        rule.onNode(hasText("Archive") and hasText("1")).performClick() // with how many notes wait there
        assertEquals(1, opened)

        archive = true
        rule.waitForIdle()
        rule.onNodeWithText("Archive").assertExists()
        rule.onAllNodesWithText("1 note archived").assertCountEquals(0) // no count under the title
        rule.onNodeWithContentDescription("Algorithms – midterm topics").assertExists()
        rule.onAllNodesWithContentDescription("Thesis ideas").assertCountEquals(0)
        rule.onAllNodesWithContentDescription("Archived").assertCountEquals(1) // the mark on its card
        rule.onNodeWithContentDescription("Close the archive").performClick()
        assertFalse(archive)
    }

    @Test
    fun archivingFromTheNotesPageGoesBackWithUndo() {
        val data = demoData()
        val toaster = Toaster()
        var back = 0
        rule.setContent { NoteDetailScreen(data, NOTE_THESIS, toaster, onBack = { back++ }) }
        // pin and archive are in the menu
        rule.onNodeWithContentDescription("More: export, delete").performClick()
        rule.onNodeWithText("Unpin").assertExists() // the demo pins it
        rule.onNodeWithText("Archive").performClick()
        assertTrue(data.store.note(NOTE_THESIS)!!.archived)
        assertEquals(1, back)
        rule.waitForIdle() // the message comes through the app's channel, on the next frame
        assertEquals("Note archived", toaster.message)
        toaster.action!!.second() // Undo
        assertFalse(data.store.note(NOTE_THESIS)!!.archived)
    }

    @Test
    fun anArchivedNotesPageTakesItOut() {
        val data = demoData()
        data.store.archiveNote(NOTE_THESIS)
        val toaster = Toaster()
        rule.setContent { NoteDetailScreen(data, NOTE_THESIS, toaster, onBack = {}) }
        rule.onNodeWithText("University · Archived").assertExists()
        rule.onNodeWithContentDescription("More: export, delete").performClick()
        rule.onAllNodesWithText("Unpin").assertCountEquals(0) // no pin while archived
        rule.onNodeWithText("Unarchive").performClick()
        assertFalse(data.store.note(NOTE_THESIS)!!.archived)
        assertTrue(data.store.note(NOTE_THESIS)!!.pinned) // pinned again, as before
        rule.waitForIdle()
        assertEquals("Note back in Notes", toaster.message)
        rule.onNodeWithContentDescription("More: export, delete").performClick()
        rule.onNodeWithText("Unpin").assertExists()
        rule.onNodeWithText("Delete note").performClick()
        rule.onNodeWithText("Delete “Thesis ideas”?").assertExists()
    }
}
