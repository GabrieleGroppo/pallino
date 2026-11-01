package com.gabriele.pallino.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.gabriele.pallino.logic.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NoteFiltersPersistenceTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val filters = NoteFilters(NoteKind.Lists, NotePin.Pinned, NO_PROJECT, NO_TAG, NoteContent.Open)

    @Test fun spaceAndFiltersSurviveARestartAndABackup() {
        val a = AppStore(testPersistence(context))
        val work = a.addSpace("Work", 0)
        a.notesSpace = work
        a.noteFilters = filters
        val b = AppStore(testPersistence(context))
        assertEquals(work, b.notesSpace)
        assertEquals(filters, b.noteFilters)
        val backup = Backup.read(Backup.write(b))
        b.eraseAll()
        b.replaceAll(backup.tasks, backup.notes, backup.settings, backup.spaces, backup.projects, backup.places)
        assertEquals(work, b.notesSpace)
        assertEquals(filters, b.noteFilters)
        b.eraseAll()
        assertNull(b.notesSpace)
        assertEquals(NoteFilters(), b.noteFilters)
    }

    @Test fun preferencesAreIncludedInMemoryBackupsTooAndFollowSpaceReordering() {
        val store = AppStore()
        val work = store.addSpace("Work", 0)
        store.notesSpace = work
        store.noteFilters = filters
        store.moveSpace(spaceIndex(work), 0)
        assertEquals(sid(0), store.notesSpace)
        val settings = Backup.read(Backup.write(store)).settings!!
        assertEquals(sid(0).value, settings["notesSpace"])
        assertEquals("Lists", settings["notesKind"])
        store.deleteSpace(sid(0), moveTo = sid(1))
        assertNull(store.notesSpace)
    }
}
