package com.gabriele.pallino.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.gabriele.pallino.data.*
import com.gabriele.pallino.data.settings.NotesLayout
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What a note's card and row say of where it is: the space only where the page shows all of them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class NoteCardPlaceScreenTest {
    @get:Rule val rule = createComposeRule()

    private fun data(): TestData {
        val data = TestData()
        val work = data.store.addSpace("Work", 0)
        val launch = data.store.addProject(work, "Launch")
        data.store.addNote(Note(NoteId(""), work, "Plan", "Text", projectId = launch.id))
        data.store.addNote(Note(NoteId(""), work, "Loose", "Text"))
        data.store.selectSpaceScope(work)
        return data
    }

    private fun cardsSay(vararg places: String, absent: List<String>) {
        places.forEach { rule.onNodeWithText(it).assertExists() }
        absent.forEach { rule.onAllNodesWithText(it).assertCountEquals(0) }
    }

    @Test fun inASpaceACardSaysItsProjectNotTheSpace() {
        val data = data()
        rule.setContent { NotesScreen(data, onNav = {}, onOpenNote = {}) }
        rule.onNodeWithContentDescription("Plan").assertExists()
        // "Work" is the page's title only: the cards don't repeat it, and a note without a project says nothing
        cardsSay("Launch", absent = listOf("Work · Launch"))
        rule.onAllNodesWithText("Work").assertCountEquals(1)
    }

    @Test fun asAListTooTheProjectNotTheSpace() {
        val data = data()
        data.store.notesLayout = NotesLayout.List
        rule.setContent { NotesScreen(data, onNav = {}, onOpenNote = {}) }
        cardsSay("Launch", absent = listOf("Work · Launch"))
        rule.onAllNodesWithText("Work").assertCountEquals(1)
    }

    @Test fun inAProjectNothingIsRepeated() {
        val data = data()
        data.store.noteFilters = data.store.noteFilters.copy(project = data.store.projects.first { it.name == "Launch" }.id.value)
        rule.setContent { NotesScreen(data, onNav = {}, onOpenNote = {}) }
        rule.onNodeWithContentDescription("Plan").assertExists()
        rule.onAllNodesWithText("Launch").assertCountEquals(1) // the page's title only
    }

    @Test fun inAllSpacesACardSaysTheSpaceAndTheProject() {
        val data = data()
        data.store.selectSpaceScope(null)
        rule.setContent { NotesScreen(data, onNav = {}, onOpenNote = {}) }
        cardsSay("Work · Launch", absent = emptyList())
        rule.onAllNodesWithText("Work").assertCountEquals(1) // the note without a project
    }
}
