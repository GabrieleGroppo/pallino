package com.gabriele.pallino.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.gabriele.pallino.logic.mergeNotes
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ArchiveTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private fun db() = testPersistence(context)

    @Test
    fun anArchivedNoteKeepsEverythingAndItsPin() {
        val s = demoStore()
        val before = s.note(NOTE_THESIS)!! // pinned, with tasks
        val tasks = s.tasksForNote(NOTE_THESIS)
        s.archiveNote(NOTE_THESIS)
        assertEquals(before.copy(archived = true), s.note(NOTE_THESIS))
        assertEquals(tasks, s.tasksForNote(NOTE_THESIS))
        s.archiveNote(NOTE_THESIS, false)
        assertEquals(before, s.note(NOTE_THESIS)) // back pinned
        // a list too
        val list = s.addNote(Note(NoteId(""), sid(1), "Groceries", "- [ ] milk", type = NoteType.List))
        s.archiveNote(list.id)
        assertTrue(s.note(list.id)!!.archived)
    }

    @Test
    fun itStaysArchivedAfterARestartABackupAndTheTrash() {
        val a = demoStore(db())
        a.archiveNote(NOTE_ALGO)
        val b = AppStore(db()) // "reopen the app"
        assertTrue(b.note(NOTE_ALGO)!!.archived)
        assertEquals(1, b.notes.count { it.archived })
        assertEquals(b.notes.toList(), Backup.read(Backup.write(b)).notes)
        val entry = b.deleteNote(NOTE_ALGO)
        val c = AppStore(db()) // the trash is saved as well
        assertTrue(c.restore(entry))
        assertTrue(c.note(NOTE_ALGO)!!.archived)
    }

    @Test
    fun aNoteFromAnOlderBackupIsntArchived() {
        val old = JSONObject("{\"id\":\"n-1\",\"space\":0,\"title\":\"Old\",\"body\":\"text\",\"pinned\":true,\"tags\":[],\"projectId\":null}")
        assertFalse(Backup.noteFrom(old).archived)
    }

    @Test
    fun aMergedNoteStaysWhereTheKeptOneIs() {
        val s = demoStore()
        val menu = s.note(NOTE_DINNER)!!
        val ideas = s.note(NOTE_DINNER_IDEAS)!!.copy(archived = true)
        assertFalse(mergeNotes(menu, ideas).archived)
        assertTrue(mergeNotes(ideas, menu).archived)
    }
}
