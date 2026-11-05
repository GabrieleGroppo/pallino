package com.gabriele.pallino.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.gabriele.pallino.logic.extractTasks
import com.gabriele.pallino.logic.notePallino
import com.gabriele.pallino.logic.parseNoteMarkdown
import com.gabriele.pallino.logic.similarNotes
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NoteTemplateTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val markdown = "## Agenda\n- [ ] Discuss the proposal\n\n## Decisions\nWrite here."

    @Test fun savingATemplateCopiesTheNoteWithoutMovingItOrItsTasks() {
        val store = editor()
        val project = store.addProject(sid(0), "Meetings")
        val source = store.addNote(Note(NoteId(""), sid(0), "Meeting", markdown, pinned = true, archived = true,
            projectId = project.id, tags = listOf("work")))
        val task = store.addTask(Task(tid(0), sid(0), "Discuss the proposal", noteId = source.id))
        val template = store.saveNoteAsTemplate(source.id)!!
        assertNotEquals(source.id, template.id)
        assertTrue(template.isTemplate)
        assertEquals(source.body, template.body)
        assertEquals(source.projectId, template.projectId)
        assertEquals(source.tags, template.tags)
        assertFalse(template.pinned)
        assertFalse(template.archived)
        assertEquals(source, store.note(source.id))
        assertEquals(listOf(task), store.tasksForNote(source.id))
        assertTrue(store.tasksForNote(template.id).isEmpty())
        assertNull(store.saveNoteAsTemplate(template.id))
    }

    @Test fun usingATemplateWritesTheDayInPlaceOfItsDateShortcuts() {
        val store = editor()
        val template = store.addNote(Note(NoteId(""), sid(0), "Meeting @date", "Started @datetime\n\n$markdown", type = NoteType.Template))
        val note = store.useTemplate(template.id, java.time.LocalDateTime.of(2026, 11, 5, 9, 15))!!
        assertEquals("Meeting 2026-11-05", note.title)
        assertEquals("Started 2026-11-05 09:15\n\n$markdown", note.body)
        // the template keeps them, for the next time
        assertEquals("Meeting @date", store.note(template.id)!!.title)
    }

    @Test fun eachUseCreatesAnIndependentNoteAndKeepsTheMarkdownAndMetadata() {
        val store = editor()
        val space = store.addSpace("Work", 0)
        val project = store.addProject(space, "Meetings")
        val template = store.addNote(Note(NoteId(""), space, "Meeting", markdown, tags = listOf("work"), projectId = project.id, type = NoteType.Template))
        val first = store.useTemplate(template.id)!!
        val second = store.useTemplate(template.id)!!
        assertEquals(3, setOf(template.id, first.id, second.id).size)
        assertEquals(NoteType.Note, first.type)
        assertEquals(template.body, first.body)
        assertEquals(template.title, first.title)
        assertEquals(space, first.space)
        assertEquals(project.id, first.projectId)
        assertEquals(template.tags, first.tags)
        store.updateNote(first.copy(body = "Completed meeting notes"))
        assertEquals(template, store.note(template.id))
        assertEquals(second, store.note(second.id))
        assertNull(store.useTemplate(first.id))
        val deleted = store.deleteNote(template.id)
        assertEquals(first.id, store.note(first.id)!!.id)
        assertEquals(second, store.note(second.id))
        assertTrue(store.restore(deleted))
        assertEquals(template, store.note(template.id))
    }

    @Test fun templatesPersistThroughDatabaseBackupAndTrash() {
        val db = testPersistence(context)
        val store = editor(db)
        val template = store.addNote(Note(NoteId(""), sid(0), "Meeting", markdown, type = NoteType.Template))
        db.close()
        val reopened = editor(testPersistence(context))
        assertEquals(template, reopened.note(template.id))
        val backup = Backup.read(Backup.write(reopened))
        assertEquals(template, backup.notes.single())
        reopened.eraseAll()
        assertEquals(0 to 1, reopened.importBackup(backup))
        assertEquals(0 to 0, reopened.importBackup(backup))
        assertEquals(template, reopened.note(template.id))
        val deleted = reopened.deleteNote(template.id)
        val afterDeletion = editor(testPersistence(context))
        assertTrue(afterDeletion.restore(deleted))
        assertEquals(template, afterDeletion.note(template.id))
        assertTrue(afterDeletion.useTemplate(template.id) != null)
    }

    @Test fun pallinoExportAndImportRetainTheTemplateType() {
        val store = editor()
        val template = store.addNote(Note(NoteId(""), sid(0), "Meeting", markdown, type = NoteType.Template))
        val exported = notePallino(template, emptyList())
        assertTrue(exported.contains("Type: template"))
        val imported = parseNoteMarkdown(exported)
        assertEquals(NoteType.Template, imported.type)
        assertEquals(markdown, imported.body)
        store.eraseAll()
        store.importNotes(listOf(imported), sid(0))
        assertTrue(store.notes.single().isTemplate)
        assertEquals(markdown, store.notes.single().body)
        assertEquals(NoteType.Note, NoteType.of(null))
        assertEquals(NoteType.Note, parseNoteMarkdown("# Old note\n\nBody").type)
    }

    @Test fun aTemplateDoesNotBecomeAnArchiveEntryOrReceiveTasksOrMergeIntoANote() {
        val store = editor()
        val template = store.addNote(Note(NoteId(""), sid(0), "Meeting", markdown, type = NoteType.Template))
        val note = store.useTemplate(template.id)!!
        val task = store.addTask(Task(tid(0), sid(0), "Discuss the proposal", noteId = note.id))
        store.attachTask(task.id, template.id)
        assertEquals(note.id, store.task(task.id)!!.noteId)
        assertTrue(extractTasks(template, store.tasks).isEmpty())
        assertTrue(similarNotes(note, store.notes).isEmpty())
        assertTrue(similarNotes(template, store.notes).isEmpty())
        assertNull(store.mergeNotes(note.id, template.id))
        store.archiveNote(template.id)
        assertFalse(store.note(template.id)!!.archived)
        store.updateNote(template.copy(pinned = true, archived = true))
        assertEquals(template, store.note(template.id))
    }
}
