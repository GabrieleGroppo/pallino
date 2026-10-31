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
        store.space = 0
        assertEquals(0, store.sharedSpaceScope)
        assertEquals(0, store.notesSpace)
        store.sharedSpaceNavigation = false
        store.space = work
        assertEquals(0, store.notesSpace)
        assertEquals(0, store.tasksSpace)
    }

    @Test fun allSpacesKeepsTheLastCaptureDestinationAndReorderingDoesNotDoubleMap() {
        val store = AppStore()
        store.addSpace("Work", 0)
        val third = store.addSpace("Third", 2)
        store.sharedSpaceNavigation = true
        store.selectSpaceScope(third)
        store.moveSpace(third, 0)
        assertEquals("Third", Spaces[store.space].name)
        assertEquals(0, store.sharedSpaceScope)
        assertEquals(0, store.notesSpace)
        store.selectSpaceScope(-1)
        assertEquals(0, store.space)
        assertEquals(-1, store.notesSpace)
        store.selectSpaceScope(0)
        assertTrue(store.deleteSpace(0, moveTo = 1))
        assertEquals(-1, store.sharedSpaceScope)
        assertEquals(-1, store.notesSpace)
        assertTrue(store.space in Spaces.indices)
    }

    @Test fun theTrialAndTheAllSpacesChoiceSurviveRestartAndBackup() {
        SqlitePersistence(context).use { db ->
            val store = AppStore(db)
            store.sharedSpaceNavigation = true
            store.selectSpaceScope(-1)
        }
        SqlitePersistence(context).use { db ->
            val store = AppStore(db)
            assertTrue(store.sharedSpaceNavigation)
            assertEquals(-1, store.sharedSpaceScope)
            assertEquals(-1, store.notesSpace)
            val backup = Backup.read(Backup.write(store))
            store.eraseAll()
            assertFalse(store.sharedSpaceNavigation)
            store.replaceAll(backup.tasks, backup.notes, backup.settings, backup.spaces, backup.projects, backup.places)
            assertTrue(store.sharedSpaceNavigation)
            assertEquals(-1, store.sharedSpaceScope)
        }
        val memory = AppStore().apply { sharedSpaceNavigation = true; selectSpaceScope(-1) }
        val settings = Backup.read(Backup.write(memory)).settings!!
        assertEquals("true", settings["sharedSpaceNavigation"])
        assertEquals("-1", settings["tasksSpace"])
    }
}
