package com.gabriele.pallino.ui

import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.TaskId
import org.junit.Assert.assertEquals
import org.junit.Test

/** Back from Search goes to the page it was opened from, as it was, also when a note found there was left for Search again. */
class AppNavigationTest {
    private val nav = AppNavigation()

    private fun openNote(id: String, from: Screen) {
        nav.openNote = NoteId(id)
        nav.noteBack = from
        nav.screen = Screen.Note
    }

    private fun openTask(id: String, from: Screen) {
        nav.taskTrail.clear()
        nav.openTask = TaskId(id)
        nav.taskBack = from
        nav.screen = Screen.Task
    }

    @Test fun backFromSearchGoesToTheOverviewItWasOpenedFrom() {
        nav.screen = Screen.Notes
        nav.openSearch()
        assertEquals(Screen.Search, nav.screen)
        nav.openSearch() // on Search already: nothing to go back to twice
        nav.backFromSearch(Screen.Tasks)
        assertEquals(Screen.Notes, nav.screen)
    }

    @Test fun aNoteSearchWasOpenedOverIsThereAgainAfterAnotherOneWasRead() {
        nav.screen = Screen.Notes
        openNote("a", from = Screen.Notes)
        nav.openSearch()
        openNote("b", from = Screen.Search)
        nav.screen = nav.noteBack // Back from the note found
        assertEquals(Screen.Search, nav.screen)
        nav.backFromSearch(Screen.Tasks)
        assertEquals(Screen.Note, nav.screen)
        assertEquals(NoteId("a"), nav.openNote)
        assertEquals(Screen.Notes, nav.noteBack)
    }

    @Test fun searchOpenedAgainFromWhatItFoundUnwindsStepByStep() {
        nav.screen = Screen.Focus
        openTask("a", from = Screen.Focus)
        nav.taskTrail.add(TaskId("parent"))
        nav.openSearch()
        openTask("b", from = Screen.Search)
        nav.openSearch()
        openNote("c", from = Screen.Search)
        nav.screen = nav.noteBack
        nav.backFromSearch(Screen.Tasks)
        assertEquals(listOf(Screen.Task, TaskId("b"), Screen.Search), listOf(nav.screen, nav.openTask, nav.taskBack))
        nav.screen = nav.taskBack
        nav.backFromSearch(Screen.Tasks)
        assertEquals(listOf(Screen.Task, TaskId("a"), Screen.Focus), listOf(nav.screen, nav.openTask, nav.taskBack))
        assertEquals(listOf(TaskId("parent")), nav.taskTrail.toList())
    }

    @Test fun anOverviewStartsTheWayBackAnew() {
        openNote("a", from = Screen.Notes)
        nav.openSearch()
        nav.screen = Screen.Tasks // a tab, from Search
        nav.openSearch()
        nav.backFromSearch(Screen.Tasks)
        assertEquals(Screen.Tasks, nav.screen)
        // nothing is left of the note's
        nav.screen = Screen.Search
        nav.backFromSearch(Screen.Focus)
        assertEquals(Screen.Focus, nav.screen)
    }
}
