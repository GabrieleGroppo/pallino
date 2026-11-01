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
class SharedSpaceTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test fun optInSharesSelectionAndDisablingRestoresIndependentScreens() {
        val store = AppStore()
        val work = store.addSpace("Work", 0)
        assertFalse(store.sharedSpaceNavigation)
        store.sharedSpaceNavigation = true
        store.taskFilters = TaskFilters(project = "p", who = "Anna", prio = 1)
        store.noteFilters = NoteFilters(project = "p", tag = "home", kind = NoteKind.Lists)
        store.selectSpaceScope(work)
        assertEquals(work, store.space)
        assertEquals(work, store.tasksSpace)
        assertEquals(work, store.notesSpace)
        assertEquals(TaskFilters(prio = 1), store.taskFilters)
        assertEquals(NoteFilters(kind = NoteKind.Lists), store.noteFilters)
        // Capture's existing dots and space menu use the same selection.
        store.space = sid(0)
        assertEquals(sid(0), store.sharedSpaceScope)
        assertEquals(sid(0), store.notesSpace)
        store.sharedSpaceNavigation = false
        store.space = work
        assertEquals(sid(0), store.notesSpace)
        assertEquals(sid(0), store.tasksSpace)
    }

    @Test fun allSpacesKeepsTheLastCaptureDestinationAndReorderingDoesNotDoubleMap() {
        val store = AppStore()
        store.addSpace("Work", 0)
        val third = store.addSpace("Third", 2)
        store.sharedSpaceNavigation = true
        store.selectSpaceScope(third)
        store.moveSpace(spaceIndex(third), 0)
        assertEquals("Third", spaceFor(store.space).name)
        assertEquals(sid(0), store.sharedSpaceScope)
        assertEquals(sid(0), store.notesSpace)
        store.selectSpaceScope(null)
        assertEquals(sid(0), store.space)
        assertNull(store.notesSpace)
        store.selectSpaceScope(sid(0))
        assertTrue(store.deleteSpace(sid(0), moveTo = sid(1)))
        assertNull(store.sharedSpaceScope)
        assertNull(store.notesSpace)
        assertTrue(spaceOf(store.space) != null)
    }

    @Test fun theTrialAndTheAllSpacesChoiceSurviveRestartAndBackup() {
        testPersistence(context).use { db ->
            val store = AppStore(db)
            store.sharedSpaceNavigation = true
            store.selectSpaceScope(null)
        }
        testPersistence(context).use { db ->
            val store = AppStore(db)
            assertTrue(store.sharedSpaceNavigation)
            assertNull(store.sharedSpaceScope)
            assertNull(store.notesSpace)
            val backup = Backup.read(Backup.write(store))
            store.eraseAll()
            assertFalse(store.sharedSpaceNavigation)
            store.replaceAll(backup.tasks, backup.notes, backup.settings, backup.spaces, backup.projects, backup.places)
            assertTrue(store.sharedSpaceNavigation)
            assertNull(store.sharedSpaceScope)
        }
        val memory = AppStore().apply { sharedSpaceNavigation = true; selectSpaceScope(null) }
        val settings = Backup.read(Backup.write(memory)).settings!!
        assertEquals("true", settings["sharedSpaceNavigation"])
        assertEquals("", settings["tasksSpace"])
    }
}
