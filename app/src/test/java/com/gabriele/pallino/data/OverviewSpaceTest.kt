package com.gabriele.pallino.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.gabriele.pallino.logic.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The space every overview shows, chosen in the side menu or with Add's dots. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OverviewSpaceTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test fun theSpacePickedIsTheOneOfEveryOverviewAndOfAdd() {
        val store = editor()
        val work = store.addSpace("Work", 0)
        store.taskFilters = TaskFilters(project = "p", who = "Anna", prio = 1)
        store.noteFilters = NoteFilters(project = "p", tag = "home", kind = NoteKind.Bookmarks)
        store.selectSpaceScope(work)
        assertEquals(work, store.space)
        assertEquals(work, store.overviewSpace)
        // what belonged to the space left goes back to any
        assertEquals(TaskFilters(prio = 1), store.taskFilters)
        assertEquals(NoteFilters(kind = NoteKind.Bookmarks), store.noteFilters)
        // Add's dots and space menu use the same selection
        store.space = sid(0)
        assertEquals(sid(0), store.overviewSpace)
    }

    @Test fun allSpacesKeepsTheLastDestinationOfAddAndReorderingDoesNotDoubleMap() {
        val store = editor()
        store.addSpace("Work", 0)
        val third = store.addSpace("Third", 2)
        store.selectSpaceScope(third)
        store.moveSpace(spaceIndex(third), 0)
        assertEquals("Third", spaceFor(store.space).name)
        assertEquals(sid(0), store.overviewSpace)
        store.selectSpaceScope(null)
        assertEquals(sid(0), store.space)
        assertNull(store.overviewSpace)
        store.selectSpaceScope(sid(0))
        assertTrue(store.deleteSpace(sid(0), moveTo = sid(1)))
        assertNull(store.overviewSpace)
        assertTrue(spaceOf(store.space) != null)
    }

    @Test fun theMenuPicksAProjectForTasksAndNotes() {
        val store = editor()
        val work = store.addSpace("Work", 0)
        store.taskFilters = TaskFilters(project = "old", who = "Anna", prio = 1)
        store.showInOverviews(work, "launch")
        assertEquals(work, store.overviewSpace)
        assertEquals(work, store.space) // Add writes there too
        assertEquals(TaskFilters(project = "launch", prio = 1), store.taskFilters)
        assertEquals("launch", store.noteFilters.project)
        // the space's Inbox: what is in none of its projects
        store.showInOverviews(work, NO_PROJECT)
        assertEquals(NO_PROJECT, store.taskFilters.project)
        assertEquals(NO_PROJECT, store.noteFilters.project)
        // All spaces: no project; Add keeps its space
        store.showInOverviews(null, "launch")
        assertNull(store.overviewSpace)
        assertNull(store.taskFilters.project)
        assertNull(store.noteFilters.project)
        assertEquals(work, store.space)
    }

    @Test fun theChoiceSurvivesRestartAndBackup() {
        testPersistence(context).use { db -> editor(db).let { it.selectSpaceScope(it.addSpace("Work", 0)) } }
        testPersistence(context).use { db ->
            val store = editor(db)
            assertEquals(sid(1), store.overviewSpace)
            val backup = Backup.read(Backup.write(store))
            store.eraseAll()
            assertNull(store.overviewSpace)
            store.replaceAll(backup.tasks, backup.notes, backup.settings, backup.spaces, backup.projects, backup.places)
            assertEquals("Work", spaceFor(store.overviewSpace!!).name)
        }
    }

    @Test fun aPhoneWhereNotesHadASpaceOfItsOwnShowsTheOneOfTasks() {
        val store = editor()
        val work = store.addSpace("Work", 0)
        // a backup from when the tabs could each have their own, with the switches of then
        val settings = Backup.read(Backup.write(store)).settings!! + mapOf(
            "tasksSpace" to sid(0).value, "notesSpace" to work.value, "space" to work.value,
            "syncSpaces" to "false", "sharedSpaceNavigation" to "true", "sideMenu" to "false", "swipeRight" to "Snooze", "searchOnTop" to "true",
        )
        store.replaceAll(emptyList(), emptyList(), settings, store.spaces.toList(), emptyList(), emptyList())
        assertEquals(sid(0), store.overviewSpace)
        assertEquals(work, store.space) // Add writes where it did
        // the dots of then are the Labs' dots of now
        assertTrue(store.spaceDots)
    }

    @Test fun theDotsAreOffUntilTurnedOnAndStaySoAfterRestartAndBackup() {
        testPersistence(context).use { db ->
            val store = editor(db)
            assertFalse(store.spaceDots)
            store.spaceDots = true
        }
        testPersistence(context).use { db ->
            val store = editor(db)
            assertTrue(store.spaceDots)
            val backup = Backup.read(Backup.write(store))
            store.eraseAll()
            assertFalse(store.spaceDots)
            store.replaceAll(backup.tasks, backup.notes, backup.settings, backup.spaces, backup.projects, backup.places)
            assertTrue(store.spaceDots)
        }
    }
}
