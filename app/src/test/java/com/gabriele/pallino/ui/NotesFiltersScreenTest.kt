package com.gabriele.pallino.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.gabriele.pallino.data.*
import com.gabriele.pallino.logic.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class NotesFiltersScreenTest {
    @get:Rule val rule = createComposeRule()

    @Test fun filtersCombineFromTheSheetAndResetRestoresTheNotes() {
        val data = TestData()
        data.store.addNote(Note(NoteId(""), sid(0), "Shopping", "- [ ] Milk", type = NoteType.List, pinned = true))
        data.store.addNote(Note(NoteId(""), sid(0), "Reading list", "- [ ] Book", type = NoteType.List))
        data.store.addNote(Note(NoteId(""), sid(0), "Thoughts", "Text"))
        rule.setContent { NotesScreen(data, onNav = {}, onOpenNote = {}) }
        rule.onNodeWithContentDescription("Filters").performClick()
        rule.onNodeWithContentDescription("Type: Lists").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Pinned: Pinned").performScrollTo().performClick()
        rule.onNodeWithText("Show 1 note").performClick()
        // lists show their titles; a note is called by its name
        rule.onNodeWithText("Shopping").assertExists()
        rule.onAllNodesWithText("Reading list").assertCountEquals(0)
        rule.onAllNodesWithContentDescription("Thoughts").assertCountEquals(0)
        rule.onNodeWithContentDescription("Filters (active)").performClick()
        rule.onNodeWithText("Reset").performClick()
        rule.onNodeWithText("Show 3 notes").performClick()
        rule.onNodeWithText("Reading list").assertExists()
        assertFalse(data.store.noteFilters.any)
    }

    @Test fun inTheArchiveAChipChoosesAnotherSpaceAndClearsItsSpecificProjectAndTag() {
        val data = TestData()
        val work = data.store.addSpace("Work", 0)
        val project = data.store.addProject(sid(0), "Home")
        data.store.addNote(Note(NoteId(""), sid(0), "Shopping", "Text", tags = listOf("home"), projectId = project.id, archived = true))
        data.store.addNote(Note(NoteId(""), work, "Meeting", "Text", archived = true))
        data.store.overviewSpace = sid(0)
        data.store.noteFilters = NoteFilters(project = project.id.value, tag = "home")
        rule.setContent { NotesScreen(data, onNav = {}, onOpenNote = {}, archive = true) }
        rule.onNodeWithContentDescription("Home, selected").assertExists()
        rule.onNodeWithContentDescription("Work").performClick()
        rule.onNodeWithContentDescription("Meeting").assertExists()
        assertEquals(NoteFilters(), data.store.noteFilters)
        assertEquals(work, data.store.overviewSpace)
    }

    @Test fun inNotesTheMenuPicksTheSpaceAndTheProjectNotChips() {
        val data = TestData()
        val work = data.store.addSpace("Work", 0)
        data.store.addProject(work, "Launch")
        data.store.selectSpaceScope(work)
        rule.setContent { NotesScreen(data, onNav = {}, onOpenNote = {}) }
        rule.onNodeWithContentDescription("Menu: spaces and projects").assertExists()
        rule.onAllNodesWithContentDescription("Work, selected").assertCountEquals(0)
        rule.onAllNodesWithContentDescription("Launch").assertCountEquals(0)
        rule.onAllNodes(hasContentDescription("Space:", substring = true)).assertCountEquals(0)
    }
}
