package me.pallino.ui

import androidx.compose.runtime.*
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import me.pallino.data.*
import me.pallino.ui.capture.CaptureState
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Labs → Space dots: Add's dots on Tasks, Notes and Focus too. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class SpaceRailScreenTest {
    @get:Rule val rule = createComposeRule()
    private fun rail() = rule.onNode(hasContentDescription("Space:", substring = true))

    @Test fun theDotsAreAbsentUntilTurnedOn() {
        val data = TestData()
        data.store.addSpace("Work", 0)
        var tab by mutableStateOf(NavTab.Tasks)
        rule.setContent {
            when (tab) {
                NavTab.Tasks -> TasksScreen(data, Toaster(), onNav = { tab = it })
                NavTab.Notes -> NotesScreen(data, onNav = { tab = it }, onOpenNote = {})
                else -> FocusScreen(data, Toaster(), onNav = { tab = it })
            }
        }
        for (t in listOf(NavTab.Tasks, NavTab.Notes, NavTab.Focus)) {
            tab = t
            rule.waitForIdle()
            rule.onAllNodes(hasContentDescription("Space:", substring = true)).assertCountEquals(0)
        }
    }

    @Test fun theDotsPickTheSpaceOfTasksAndNotesAcrossTabs() {
        val data = TestData()
        val work = data.store.addSpace("Work", 0)
        data.store.addTask(Task(tid(0), sid(0), "Personal task", day = inDays(0)))
        data.store.addTask(Task(tid(0), work, "Work task", day = inDays(0)))
        data.store.addNote(Note(NoteId(""), sid(0), "Personal note", "Body"))
        data.store.addNote(Note(NoteId(""), work, "Work note", "Body"))
        data.store.spaceDots = true
        data.store.navigation = TASKS_FIRST // with Focus in the bar
        data.store.selectSpaceScope(null)
        var tab by mutableStateOf(NavTab.Tasks)
        rule.setContent {
            when (tab) {
                NavTab.Tasks -> TasksScreen(data, Toaster(), onNav = { tab = it })
                NavTab.Notes -> NotesScreen(data, onNav = { tab = it }, onOpenNote = {})
                else -> FocusScreen(data, Toaster(), onNav = { tab = it })
            }
        }
        // All spaces, from the menu: no dot is picked, and the next is the first space
        rule.onNodeWithContentDescription("Space: All spaces. Tap or slide to pick one of 2.").assertExists()
        rule.onNodeWithText("Work task").assertExists()
        rail().performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(sid(0), data.store.overviewSpace)
        rail().performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(work, data.store.overviewSpace)
        assertEquals(work, data.store.space) // Add writes there too
        rule.onNodeWithText("Work task").assertExists()
        rule.onAllNodesWithText("Personal task").assertCountEquals(0)
        rule.onNodeWithText("Notes").performClick()
        rule.onNodeWithContentDescription("Space: Work, 2 of 2. Tap or slide to change.").assertExists()
        rule.onNodeWithContentDescription("Work note").assertExists()
        rule.onAllNodesWithContentDescription("Personal note").assertCountEquals(0)
        rail().performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithContentDescription("Personal note").assertExists()
        rule.onNodeWithText("Tasks").performClick()
        rail().performTouchInput { swipe(start = center.copy(y = 4f), end = center.copy(y = height - 4f), durationMillis = 500) }
        assertEquals(work, data.store.overviewSpace)
        rule.onNodeWithText("Work task").assertExists()
        // Focus is free, for now: every space's tasks and no dots
        rule.onNodeWithText("Focus").performClick()
        rule.onNodeWithText("Personal task").assertExists()
        rule.onNodeWithText("Work task").assertExists()
        rule.onAllNodes(hasContentDescription("Space:", substring = true)).assertCountEquals(0)
    }

    @Test fun theDotsStayInThePlaceTheyHaveOnAddWhenTheTabChanges() {
        val data = TestData()
        data.store.addSpace("Work", 0)
        data.store.addSpace("Third", 1)
        data.store.spaceDots = true
        var tab by mutableStateOf<NavTab?>(null)
        rule.setContent {
            when (tab) {
                null -> CaptureScreen(data, CaptureState(), Toaster())
                NavTab.Tasks -> TasksScreen(data, Toaster(), onNav = { tab = it })
                NavTab.Notes -> NotesScreen(data, onNav = { tab = it }, onOpenNote = {})
                else -> FocusScreen(data, Toaster(), onNav = { tab = it })
            }
        }
        // the dots themselves: the overviews' pill is drawn around them
        val onAdd = rail().fetchSemanticsNode().boundsInRoot
        assertEquals(rule.onRoot().fetchSemanticsNode().boundsInRoot.center.y, onAdd.center.y, 0.5f)
        for (overview in listOf(NavTab.Tasks, NavTab.Notes)) {
            tab = overview
            rule.waitForIdle()
            val there = rail().fetchSemanticsNode().boundsInRoot
            assertEquals("$overview left", onAdd.left, there.left, 0.5f)
            assertEquals("$overview right", onAdd.right, there.right, 0.5f)
            assertEquals("$overview top", onAdd.top, there.top, 0.5f)
            assertEquals("$overview bottom", onAdd.bottom, there.bottom, 0.5f)
        }
    }

    @Test fun notInTheArchiveNorWhileSelectingNotes() {
        val data = TestData()
        data.store.addSpace("Work", 0)
        data.store.addNote(Note(NoteId(""), sid(0), "Personal note", "Body"))
        data.store.spaceDots = true
        var archive by mutableStateOf(true)
        rule.setContent { NotesScreen(data, onNav = {}, onOpenNote = {}, archive = archive) }
        rule.onAllNodes(hasContentDescription("Space:", substring = true)).assertCountEquals(0)
        archive = false
        rule.waitForIdle()
        rail().assertExists()
        rule.onNodeWithContentDescription("Personal note").performTouchInput { longClick() }
        rule.onAllNodes(hasContentDescription("Space:", substring = true)).assertCountEquals(0)
    }
}
