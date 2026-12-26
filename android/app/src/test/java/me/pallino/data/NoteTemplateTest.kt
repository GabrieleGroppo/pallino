package me.pallino.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import me.pallino.logic.extractTasks
import me.pallino.logic.notePallino
import me.pallino.logic.parseNoteMarkdown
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

    @Test fun aTemplateDoesNotBecomeAnArchiveEntryOrReceiveTasks() {
        val store = editor()
        val template = store.addNote(Note(NoteId(""), sid(0), "Meeting", markdown, type = NoteType.Template))
        val note = store.addNote(Note(NoteId(""), sid(0), "Meeting", markdown))
        val task = store.addTask(Task(tid(0), sid(0), "Discuss the proposal", noteId = note.id))
        store.attachTask(task.id, template.id)
        assertEquals(note.id, store.task(task.id)!!.noteId)
        assertTrue(extractTasks(template, store.tasks).isEmpty())
        store.archiveNote(template.id)
        assertFalse(store.note(template.id)!!.archived)
        store.updateNote(template.copy(pinned = true, archived = true))
        assertEquals(template, store.note(template.id))
    }
}
