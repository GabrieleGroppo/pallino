package com.gabriele.pallino.ui

import com.gabriele.pallino.data.TestData
import com.gabriele.pallino.data.demoData
import com.gabriele.pallino.data.editor
import com.gabriele.pallino.data.sid
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.NoteId
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.gabriele.pallino.data.DataEditor
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteType
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class NoteTemplateScreenTest {
    @get:Rule val rule = createComposeRule()
    private val markdown = "## Agenda\n- [ ] Discuss the proposal"

    @Test fun theMenuOfNotesOpensOnlyTemplatesAndCanCreateOneInTheSelectedSpace() {
        val data = TestData()
        val work = data.store.addSpace("Work", 0)
        data.store.addNote(Note(NoteId(""), sid(0), "An ordinary note", "Body"))
        data.store.addNote(Note(NoteId(""), sid(0), "Meeting template", markdown, type = NoteType.Template))
        var templates by mutableStateOf(false)
        var createdIn: SpaceId? = null
        rule.setContent {
            NotesScreen(data, onNav = {}, onOpenNote = {}, templates = templates,
                onOpenTemplates = { templates = true }, onBack = { templates = false },
                onCreateTemplate = { createdIn = it })
        }
        rule.onNodeWithContentDescription("An ordinary note").assertExists()
        rule.onAllNodesWithContentDescription("Meeting template").assertCountEquals(0)
        // in the header's menu, with import and the archive
        rule.onNodeWithContentDescription("More: import, templates, archive").performClick()
        rule.onNodeWithText("Import notes").assertExists()
        rule.onNodeWithText("Archive").assertExists()
        rule.onNodeWithText("Templates").performClick()
        rule.onNodeWithText("1 template").assertExists()
        rule.onNodeWithContentDescription("Meeting template").assertExists()
        rule.onAllNodesWithContentDescription("An ordinary note").assertCountEquals(0)
        rule.onNodeWithContentDescription("Work").performClick()
        rule.onNodeWithText("0 templates").assertExists()
        rule.onNodeWithContentDescription("New template").performClick()
        assertEquals(work, createdIn)
        rule.onNodeWithContentDescription("Close templates").performClick()
        assertFalse(templates)
    }

    @Test fun savingAnExistingNoteFromItsMenuMakesATemplate() {
        val data = TestData()
        val note = data.store.addNote(Note(NoteId(""), sid(0), "Meeting", markdown))
        val toaster = Toaster()
        rule.setContent { NoteDetailScreen(data, note.id, toaster, onBack = {}) }
        rule.onNodeWithContentDescription("More: export, delete").performClick()
        rule.onNodeWithText("Save as template").performClick()
        val template = data.store.notes.single { it.isTemplate }
        assertEquals(note.body, template.body)
        assertEquals(note, data.store.note(note.id))
        assertEquals("Template saved", toaster.message)
    }

    /**
     * A note has no title over its text: its name (a template's @shortcut) is changed from its menu. The dialog itself
     * isn't opened here, as a text field in a dialog never lets Robolectric's Compose be idle; renaming is tested in
     * NoteViewModelTest.
     */
    @Test fun theNameIsChangedFromTheMenu() {
        val data = TestData()
        val template = data.store.addNote(Note(NoteId(""), sid(0), "Meeting", markdown, type = NoteType.Template))
        rule.setContent { NoteDetailScreen(data, template.id, Toaster(), onBack = {}) }
        rule.onAllNodesWithText("Meeting").assertCountEquals(0)
        rule.onNodeWithText("Type @meeting in a note", substring = true).assertExists()
        rule.onNodeWithContentDescription("More: export, delete").performClick()
        rule.onNodeWithText("Rename").assertExists()
    }

    @Test fun aNewTemplateCanBeEditedUsedAndFilledWithoutChangingTheOriginal() {
        val data = TestData()
        val template = data.store.addNote(Note(NoteId(""), sid(0), "Meeting", "", type = NoteType.Template))
        var noteId by mutableStateOf(template.id)
        rule.setContent {
            NoteDetailScreen(data, noteId, Toaster(), onBack = {}, initialEditing = true,
                onUseTemplate = { id -> noteId = data.store.useTemplate(id)!!.id })
        }
        rule.onNodeWithContentDescription("Template Markdown").performTextReplacement(markdown)
        rule.onNodeWithContentDescription("Preview").performClick()
        rule.onNodeWithText("Agenda").assertExists()
        rule.onAllNodesWithText("Extract tasks").assertCountEquals(0)
        rule.onAllNodesWithContentDescription("Archive").assertCountEquals(0)
        rule.onNodeWithText("Use template").performClick()
        rule.onNodeWithContentDescription("Note Markdown").performTextReplacement("## Decisions\nThe proposal was approved.")
        rule.onNodeWithContentDescription("Preview").performClick()
        rule.onNodeWithText("Decisions").assertExists()
        assertEquals(markdown, data.store.note(template.id)!!.body)
        assertTrue(data.store.note(template.id)!!.isTemplate)
        assertFalse(data.store.note(noteId)!!.isTemplate)
        assertEquals("Meeting", data.store.note(noteId)!!.title)
        assertEquals(2, data.store.notes.size)
    }

    @Test fun deletingATemplateCanBeUndoneAndKeepsNotesCreatedFromIt() {
        val data = TestData()
        val template = data.store.addNote(Note(NoteId(""), sid(0), "Meeting template", markdown, type = NoteType.Template))
        val note = data.store.useTemplate(template.id)!!
        val toaster = Toaster()
        var wentBack = false
        rule.setContent { NoteDetailScreen(data, template.id, toaster, onBack = { wentBack = true }) }
        rule.onNodeWithContentDescription("More: export, delete").performClick()
        rule.onNodeWithText("Delete template").performClick()
        rule.onNodeWithText("Delete", substring = false).performClick()
        assertTrue(wentBack)
        assertNull(data.store.note(template.id))
        assertEquals(note, data.store.note(note.id))
        rule.runOnIdle { toaster.action!!.second() }
        assertEquals(template, data.store.note(template.id))
    }
}
