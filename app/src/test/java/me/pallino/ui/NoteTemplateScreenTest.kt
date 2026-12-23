package me.pallino.ui

import me.pallino.data.TestData
import me.pallino.data.sid
import me.pallino.data.SpaceId
import me.pallino.data.NoteId
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import me.pallino.data.Note
import me.pallino.data.NoteType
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
        rule.onAllNodesWithText("1 template").assertCountEquals(0) // no count under the title
        rule.onNodeWithContentDescription("Meeting template").assertExists()
        rule.onAllNodesWithContentDescription("An ordinary note").assertCountEquals(0)
        rule.onNodeWithContentDescription("Work").performClick()
        rule.onAllNodesWithContentDescription("Meeting template").assertCountEquals(0)
        rule.onNodeWithContentDescription("New template").performClick()
        assertEquals(work, createdIn)
        rule.onNodeWithContentDescription("Close templates").performClick()
        assertFalse(templates)
    }

    @Test fun aNewTemplateCanBeEditedUsedAndFilledWithoutChangingTheOriginal() {
        val data = TestData()
        val template = data.store.addNote(Note(NoteId(""), sid(0), "Meeting", "", type = NoteType.Template))
        var noteId by mutableStateOf(template.id)
        rule.setContent {
            NoteDetailScreen(data, noteId, Toaster(), onBack = {}, initialEditing = true,
                onUseTemplate = { id -> noteId = data.store.useTemplate(id)!!.id })
        }
        rule.onNodeWithContentDescription("Note").performTextReplacement(markdown)
        rule.lockNote()
        rule.onNodeWithText("Agenda", substring = true).assertExists()
        rule.onNodeWithContentDescription("More").performClick()
        rule.onAllNodesWithText("Find tasks in it").assertCountEquals(0)
        rule.onAllNodesWithText("Archive").assertCountEquals(0)
        rule.onNodeWithText("New note from it").performClick()
        rule.onNodeWithContentDescription("Note").performTextReplacement("## Decisions\nThe proposal was approved.")
        rule.lockNote()
        rule.onNodeWithText("Decisions", substring = true).assertExists()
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
        rule.onNodeWithContentDescription("More").performClick()
        rule.onNodeWithText("Delete").performClick()
        assertTrue(wentBack)
        assertNull(data.store.note(template.id))
        assertEquals(note, data.store.note(note.id))
        rule.runOnIdle { toaster.action!!.second() }
        assertEquals(template, data.store.note(template.id))
    }
}
