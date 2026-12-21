package me.pallino.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import me.pallino.data.*
import me.pallino.data.settings.NotesLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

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

    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun listNotesWrapAndShareThreeLinesBetweenTheLeadAndPreview() {
        val data = TestData()
        val single = "A long note with only one paragraph. ".repeat(15).trim()
        val lead = "A long opening paragraph. ".repeat(15).trim()
        val preview = "The next paragraph. ".repeat(15).trim()
        data.store.apply {
            notesLayout = NotesLayout.List
            addNote(Note(NoteId(""), sid(0), "Single", single))
            addNote(Note(NoteId(""), sid(0), "Multiple", "$lead\n\n$preview"))
        }
        rule.setContent { NotesScreen(data, onNav = {}, onOpenNote = {}) }
        fun checkLines(text: String, lines: Int) {
            val node = rule.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode()
            val layouts = mutableListOf<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts)
            assertEquals(lines, layouts.single().lineCount)
            assertTrue(layouts.single().isLineEllipsized(lines - 1))
        }
        checkLines(single, 3)
        checkLines(lead, 2)
        checkLines(preview, 1)
    }

    @Test fun inASpaceACardSaysItsProjectNotTheSpace() {
        val data = data()
        rule.setContent { NotesScreen(data, onNav = {}, onOpenNote = {}) }
        rule.onNodeWithContentDescription("Plan").assertExists()
        // "Work" is the path's and the page's title only: the cards don't repeat it, and a note without a project says nothing
        cardsSay("Launch", absent = listOf("Work · Launch"))
        rule.onAllNodesWithText("Work").assertCountEquals(2)
    }

    @Test fun asAListTooTheProjectNotTheSpace() {
        val data = data()
        data.store.notesLayout = NotesLayout.List
        rule.setContent { NotesScreen(data, onNav = {}, onOpenNote = {}) }
        cardsSay("Launch", absent = listOf("Work · Launch"))
        rule.onAllNodesWithText("Work").assertCountEquals(2)
    }

    @Test fun inAProjectNothingIsRepeated() {
        val data = data()
        data.store.noteFilters = data.store.noteFilters.copy(project = data.store.projects.first { it.name == "Launch" }.id.value)
        rule.setContent { NotesScreen(data, onNav = {}, onOpenNote = {}) }
        rule.onNodeWithContentDescription("Plan").assertExists()
        rule.onAllNodesWithText("Launch").assertCountEquals(2) // the path's and the page's title only
    }

    @Test fun inAllSpacesACardSaysTheSpaceAndTheProject() {
        val data = data()
        data.store.selectSpaceScope(null)
        rule.setContent { NotesScreen(data, onNav = {}, onOpenNote = {}) }
        cardsSay("Work · Launch", absent = emptyList())
        rule.onAllNodesWithText("Work").assertCountEquals(1) // the note without a project
    }
}
