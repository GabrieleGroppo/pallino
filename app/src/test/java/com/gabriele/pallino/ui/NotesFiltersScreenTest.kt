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
        val store = AppStore()
        store.addNote(Note(NoteId(""), sid(0), "Shopping", "- [ ] Milk", type = NoteType.List, pinned = true))
        store.addNote(Note(NoteId(""), sid(0), "Reading list", "- [ ] Book", type = NoteType.List))
        store.addNote(Note(NoteId(""), sid(0), "Thoughts", "Text"))
        rule.setContent { NotesScreen(store, onNav = {}, onOpenNote = {}) }
        rule.onNodeWithContentDescription("Filters").performClick()
        rule.onNodeWithContentDescription("Type: Lists").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Pinned: Pinned").performScrollTo().performClick()
        rule.onNodeWithText("Show 1 note").performClick()
        rule.onNodeWithText("Shopping").assertExists()
        rule.onAllNodesWithText("Reading list").assertCountEquals(0)
        rule.onAllNodesWithText("Thoughts").assertCountEquals(0)
        rule.onNodeWithContentDescription("Filters (active)").performClick()
        rule.onNodeWithText("Reset").performClick()
        rule.onNodeWithText("Show 3 notes").performClick()
        rule.onNodeWithText("Reading list").assertExists()
        assertFalse(store.noteFilters.any)
    }

    @Test fun choosingAnotherSpaceClearsItsSpecificProjectAndTag() {
        val store = AppStore()
        val work = store.addSpace("Work", 0)
        val project = store.addProject(sid(0), "Home")
        store.addNote(Note(NoteId(""), sid(0), "Shopping", "Text", tags = listOf("home"), projectId = project.id))
        store.addNote(Note(NoteId(""), work, "Meeting", "Text"))
        store.notesSpace = sid(0)
        store.noteFilters = NoteFilters(project = project.id.value, tag = "home")
        rule.setContent { NotesScreen(store, onNav = {}, onOpenNote = {}) }
        rule.onNodeWithContentDescription("Work").performClick()
        rule.onNodeWithText("Meeting").assertExists()
        assertEquals(NoteFilters(), store.noteFilters)
        assertEquals(work, store.notesSpace)
    }
}
