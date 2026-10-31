package com.gabriele.pallino.ui

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.gabriele.pallino.data.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class SharedSpaceScreenTest {
    @get:Rule val rule = createComposeRule()
    private fun rail() = rule.onNode(hasContentDescription("Space:", substring = true))

    @Test fun theRailFiltersTasksNotesFocusAndItsReviewAcrossTabs() {
        val store = AppStore()
        val work = store.addSpace("Work", 0)
        store.addTask(Task(0, 0, "Personal task", day = 0))
        store.addTask(Task(0, work, "Work task", day = 0))
        store.addNote(Note("", 0, "Personal note", "Body"))
        store.addNote(Note("", work, "Work note", "Body"))
        store.sharedSpaceNavigation = true
        var tab by mutableStateOf(NavTab.Tasks)
        rule.setContent {
            when (tab) {
                NavTab.Tasks -> TasksScreen(store, Toaster(), onNav = { tab = it })
                NavTab.Notes -> NotesScreen(store, onNav = { tab = it }, onOpenNote = {})
                else -> FocusScreen(store, Toaster(), onNav = { tab = it })
            }
        }
        rail().performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(work, store.space)
        rule.onNodeWithText("Work task").assertExists()
        rule.onAllNodesWithText("Personal task").assertCountEquals(0)
        rule.onNodeWithText("Notes").performClick()
        rule.onNodeWithText("Work note").assertExists()
        rule.onAllNodesWithText("Personal note").assertCountEquals(0)
        rule.onNodeWithText("Focus").performClick()
        rule.onNodeWithText("Work task").assertExists()
        rule.onAllNodesWithText("Personal task").assertCountEquals(0)
        rule.onNodeWithText("Start").performClick()
        rule.onNodeWithText("Work task").assertExists()
        rule.onAllNodesWithText("Personal task").assertCountEquals(0)
    }

    @Test fun slidingTheRailReachesTheFirstAndLastSpaceWithoutWrapping() {
        val store = AppStore()
        store.addSpace("Work", 0)
        val third = store.addSpace("Third", 1)
        store.sharedSpaceNavigation = true
        rule.setContent { SpaceNavigationRail(store.sharedSpaceScope, store::selectSpaceScope, Modifier) }
        rail().performTouchInput { swipe(start = center.copy(y = height - 4f), end = center.copy(y = 4f), durationMillis = 500) }
        assertEquals(-1, store.sharedSpaceScope)
        rail().performTouchInput { swipe(start = center.copy(y = 4f), end = center.copy(y = height - 4f), durationMillis = 500) }
        assertEquals(third, store.sharedSpaceScope)
        assertEquals(third, store.notesSpace)
    }

    @Test fun theTrialIsAbsentUntilEnabled() {
        val store = AppStore()
        rule.setContent { NotesScreen(store, onNav = {}, onOpenNote = {}) }
        rule.onAllNodes(hasContentDescription("Space:", substring = true)).assertCountEquals(0)
        rule.onNodeWithContentDescription("All, selected").assertExists()
    }
}
