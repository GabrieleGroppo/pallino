package me.pallino.ui

import me.pallino.data.NoteId
import me.pallino.data.TaskId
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
        nav.screen = Screen.Archive
        nav.openSearch()
        assertEquals(Screen.Search, nav.screen)
        nav.openSearch() // on Search already: nothing to go back to twice
        nav.backFromSearch(Screen.Tasks)
        assertEquals(Screen.Archive, nav.screen)
    }

    @Test fun aNoteSearchWasOpenedOverIsThereAgainAfterAnotherOneWasRead() {
        nav.screen = Screen.Archive
        openNote("a", from = Screen.Archive)
        nav.openSearch()
        openNote("b", from = Screen.Search)
        nav.screen = nav.noteBack // Back from the note found
        assertEquals(Screen.Search, nav.screen)
        nav.backFromSearch(Screen.Tasks)
        assertEquals(Screen.Note, nav.screen)
        assertEquals(NoteId("a"), nav.openNote)
        assertEquals(Screen.Archive, nav.noteBack)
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
        openNote("a", from = Screen.Archive)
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

    private fun at() = listOf(nav.screen, if (nav.screen == Screen.Note) nav.openNote else nav.openTask)

    @Test fun theNoteATaskWasOpenedFromLeadsOutAgain() {
        nav.showNote(Screen.Archive, NoteId("n"))
        nav.showTask(Screen.Note, TaskId("t"))
        nav.showNote(Screen.Task, NoteId("n")) // the task's page names its note: the one it was opened from
        assertEquals(listOf(Screen.Note, NoteId("n")), at())
        nav.backFromNote()
        assertEquals(Screen.Archive, nav.screen)
    }

    @Test fun backFromATaskReachedFromANoteGoesToTheNoteAndThenOut() {
        nav.showNote(Screen.Archive, NoteId("n"))
        nav.showTask(Screen.Note, TaskId("t"))
        nav.backFromTask()
        assertEquals(listOf(Screen.Note, NoteId("n")), at())
        nav.backFromNote()
        assertEquals(Screen.Archive, nav.screen)
    }

    @Test fun notesAndTasksOpenedFromEachOtherUnwindTheWayTheyWereOpened() {
        nav.showNote(Screen.Archive, NoteId("a"))
        nav.showTask(Screen.Note, TaskId("t"))
        nav.showNote(Screen.Task, NoteId("b")) // another note the task is in
        nav.showTask(Screen.Note, TaskId("u"))
        nav.backFromTask()
        assertEquals(listOf(Screen.Note, NoteId("b")), at())
        nav.backFromNote()
        assertEquals(listOf(Screen.Task, TaskId("t")), at())
        nav.backFromTask()
        assertEquals(listOf(Screen.Note, NoteId("a")), at())
        nav.backFromNote()
        assertEquals(Screen.Archive, nav.screen)
    }

    @Test fun aSubtaskOpenedOnTheWayIsWalkedBackBeforeTheNote() {
        nav.showNote(Screen.Archive, NoteId("n"))
        nav.showTask(Screen.Note, TaskId("t"))
        nav.taskTrail.add(nav.openTask)
        nav.openTask = TaskId("sub")
        nav.backFromTask()
        assertEquals(listOf(Screen.Task, TaskId("t")), at())
        nav.backFromTask()
        assertEquals(listOf(Screen.Note, NoteId("n")), at())
    }

    @Test fun aNoteLinkedFromANoteKeepsTheWayBackThroughTheTask() {
        nav.showNote(Screen.Archive, NoteId("a"))
        nav.showTask(Screen.Note, TaskId("t"))
        nav.showNote(Screen.Task, NoteId("b"))
        nav.showNoteInstead(NoteId("c"))
        nav.backFromNote()
        assertEquals(listOf(Screen.Task, TaskId("t")), at())
        nav.backFromTask()
        assertEquals(listOf(Screen.Note, NoteId("a")), at())
        nav.backFromNote()
        assertEquals(Screen.Archive, nav.screen)
    }

    @Test fun searchOverANoteFromATaskStillLeadsOut() {
        nav.showNote(Screen.Archive, NoteId("a"))
        nav.showTask(Screen.Note, TaskId("t"))
        nav.showNote(Screen.Task, NoteId("b"))
        nav.openSearch()
        nav.showNote(Screen.Search, NoteId("c"))
        nav.backFromNote()
        nav.backFromSearch(Screen.Tasks)
        assertEquals(listOf(Screen.Note, NoteId("b")), at())
        nav.backFromNote()
        nav.backFromTask()
        nav.backFromNote()
        assertEquals(Screen.Archive, nav.screen)
    }

    @Test fun aSecondBackForTheSameStepDoesNothing() {
        nav.showNote(Screen.Archive, NoteId("n"))
        nav.showTask(Screen.Note, TaskId("t"))
        nav.backFromTask()
        nav.backFromTask() // the task's page, closing, asks again
        assertEquals(listOf(Screen.Note, NoteId("n")), at())
        nav.backFromNote()
        nav.backFromNote()
        assertEquals(Screen.Archive, nav.screen)
    }
}
