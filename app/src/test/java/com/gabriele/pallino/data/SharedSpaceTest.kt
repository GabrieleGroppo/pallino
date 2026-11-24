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
        val store = editor()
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
        val store = editor()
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
            val store = editor(db)
            store.sharedSpaceNavigation = true
            store.selectSpaceScope(null)
        }
        testPersistence(context).use { db ->
            val store = editor(db)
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
        val memory = editor().apply { sharedSpaceNavigation = true; selectSpaceScope(null) }
        val settings = Backup.read(Backup.write(memory)).settings!!
        assertEquals("true", settings["sharedSpaceNavigation"])
        assertEquals("", settings["tasksSpace"])
    }

    @Test fun theSameSpaceOnEveryTabSharesTheSelectionWithoutTheLabsDots() {
        val store = editor()
        val work = store.addSpace("Work", 0)
        assertFalse(store.syncSpaces)
        assertFalse(store.spacesShared)
        store.syncSpaces = true
        assertTrue(store.spacesShared)
        assertFalse(store.sharedSpaceNavigation) // the dots on every tab stay off
        // Add's dots move Notes and Tasks…
        store.space = work
        assertEquals(work, store.tasksSpace)
        assertEquals(work, store.notesSpace)
        // …a chip of Notes or Tasks moves the others and Add; All leaves Add on its last space
        store.selectSpaceScope(sid(0))
        assertEquals(sid(0), store.space)
        store.selectSpaceScope(null)
        assertNull(store.tasksSpace)
        assertNull(store.notesSpace)
        assertEquals(sid(0), store.space)
        // off: each tab keeps its own again
        store.syncSpaces = false
        store.space = work
        assertNull(store.notesSpace)
        assertNull(store.tasksSpace)
    }

    @Test fun theSameSpaceOnEveryTabSurvivesRestartAndBackup() {
        testPersistence(context).use { db -> editor(db).syncSpaces = true }
        testPersistence(context).use { db ->
            val store = editor(db)
            assertTrue(store.syncSpaces)
            val backup = Backup.read(Backup.write(store))
            store.eraseAll()
            assertFalse(store.syncSpaces)
            store.replaceAll(backup.tasks, backup.notes, backup.settings, backup.spaces, backup.projects, backup.places)
            assertTrue(store.syncSpaces)
        }
        // a backup from before the switch has no such setting: each tab keeps its own space
        val old = editor().apply { syncSpaces = true }
        val settings = Backup.read(Backup.write(old)).settings!!.toMutableMap().apply { remove("syncSpaces") }
        old.replaceAll(emptyList(), emptyList(), settings, old.spaces.toList(), emptyList(), emptyList())
        assertFalse(old.syncSpaces)
    }
    @Test fun theSideMenuSharesTheSpaceAndPicksAProjectForTasksAndNotes() {
        val store = editor()
        val work = store.addSpace("Work", 0)
        assertFalse(store.sideMenu)
        store.sideMenu = true
        assertTrue(store.spacesShared)
        assertFalse(store.sharedSpaceNavigation) // no dots
        store.taskFilters = TaskFilters(project = "old", who = "Anna", prio = 1)
        store.showInOverviews(work, "launch")
        assertEquals(work, store.tasksSpace)
        assertEquals(work, store.notesSpace)
        assertEquals(work, store.space) // Add writes there too
        assertEquals(TaskFilters(project = "launch", prio = 1), store.taskFilters)
        assertEquals("launch", store.noteFilters.project)
        // the space's Inbox: what is in none of its projects
        store.showInOverviews(work, NO_PROJECT)
        assertEquals(NO_PROJECT, store.taskFilters.project)
        assertEquals(NO_PROJECT, store.noteFilters.project)
        // All spaces: no project; Add keeps its space
        store.showInOverviews(null, "launch")
        assertNull(store.tasksSpace)
        assertNull(store.notesSpace)
        assertNull(store.taskFilters.project)
        assertNull(store.noteFilters.project)
        assertEquals(work, store.space)
        // off: each tab keeps its own space again
        store.sideMenu = false
        assertFalse(store.spacesShared)
    }

    @Test fun theSideMenuSurvivesRestartAndBackup() {
        testPersistence(context).use { db -> editor(db).sideMenu = true }
        testPersistence(context).use { db ->
            val store = editor(db)
            assertTrue(store.sideMenu)
            val backup = Backup.read(Backup.write(store))
            store.eraseAll()
            assertFalse(store.sideMenu)
            store.replaceAll(backup.tasks, backup.notes, backup.settings, backup.spaces, backup.projects, backup.places)
            assertTrue(store.sideMenu)
        }
        // a backup from before the switch has no such setting: no side menu
        val old = editor().apply { sideMenu = true }
        val settings = Backup.read(Backup.write(old)).settings!!.toMutableMap().apply { remove("sideMenu") }
        old.replaceAll(emptyList(), emptyList(), settings, old.spaces.toList(), emptyList(), emptyList())
        assertFalse(old.sideMenu)
    }
}

