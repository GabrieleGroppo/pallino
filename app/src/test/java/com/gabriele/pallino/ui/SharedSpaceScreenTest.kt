package com.gabriele.pallino.ui

import com.gabriele.pallino.ui.capture.CaptureState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.input.TextFieldValue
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
import com.gabriele.pallino.ui.notes.ListDraft

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class SharedSpaceScreenTest {
    @get:Rule val rule = createComposeRule()
    private fun rail() = rule.onNode(hasContentDescription("Space:", substring = true))

    @Test fun theRailFiltersTasksNotesFocusAndItsReviewAcrossTabs() {
        val data = TestData()
        val work = data.store.addSpace("Work", 0)
        data.store.addTask(Task(tid(0), sid(0), "Personal task", day = inDays(0)))
        data.store.addTask(Task(tid(0), work, "Work task", day = inDays(0)))
        data.store.addNote(Note(NoteId(""), sid(0), "Personal note", "Body"))
        data.store.addNote(Note(NoteId(""), work, "Work note", "Body"))
        data.store.sharedSpaceNavigation = true
        var tab by mutableStateOf(NavTab.Tasks)
        rule.setContent {
            when (tab) {
                NavTab.Tasks -> TasksScreen(data, Toaster(), onNav = { tab = it })
                NavTab.Notes -> NotesScreen(data, onNav = { tab = it }, onOpenNote = {})
                else -> FocusScreen(data, Toaster(), onNav = { tab = it })
            }
        }
        rail().performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(work, data.store.space)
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
        val data = TestData()
        data.store.addSpace("Work", 0)
        val third = data.store.addSpace("Third", 1)
        data.store.sharedSpaceNavigation = true
        rule.setContent { SpaceNavigationRail(Spaces.toList(), data.store.sharedSpaceScope, { data.store.selectSpaceScope(it) }, Modifier) }
        rail().performTouchInput { swipe(start = center.copy(y = height - 4f), end = center.copy(y = 4f), durationMillis = 500) }
        // the first dot is the first space: All spaces is not on the rail
        assertEquals(sid(0), data.store.sharedSpaceScope)
        rail().performTouchInput { swipe(start = center.copy(y = 4f), end = center.copy(y = height - 4f), durationMillis = 500) }
        assertEquals(third, data.store.sharedSpaceScope)
        assertEquals(third, data.store.notesSpace)
    }

    @Test fun allSpacesIsAButtonAtTheTopOfTheOverviewsAndNotADot() {
        val data = TestData()
        val work = data.store.addSpace("Work", 0)
        data.store.addTask(Task(tid(0), sid(0), "Personal task", day = inDays(0)))
        data.store.addTask(Task(tid(0), work, "Work task", day = inDays(0)))
        data.store.sharedSpaceNavigation = true
        var tab by mutableStateOf(NavTab.Tasks)
        rule.setContent {
            when (tab) {
                NavTab.Tasks -> TasksScreen(data, Toaster(), onNav = { tab = it })
                NavTab.Notes -> NotesScreen(data, onNav = { tab = it }, onOpenNote = {})
                else -> FocusScreen(data, Toaster(), onNav = { tab = it })
            }
        }
        // one dot per space, and only All at the top: no chip for each space
        rule.onNodeWithContentDescription("Space: Personal, 1 of 2. Tap or slide to change.").assertExists()
        rule.onAllNodesWithContentDescription("Work").assertCountEquals(0)
        rule.onNodeWithContentDescription("All").performClick()
        assertNull(data.store.sharedSpaceScope)
        rule.onNodeWithContentDescription("All, selected").assertExists()
        rule.onNodeWithContentDescription("Space: All spaces. Tap or slide to pick one of 2.").assertExists()
        rule.onNodeWithText("Work task").assertExists()
        rule.onNodeWithText("Personal task").assertExists()
        // from All spaces the next dot is the first space
        rail().performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(sid(0), data.store.sharedSpaceScope)
        rule.onAllNodesWithText("Work task").assertCountEquals(0)

        rule.onNodeWithText("Notes").performClick()
        rule.onNodeWithContentDescription("All").performClick()
        assertNull(data.store.sharedSpaceScope)
        rule.onNodeWithContentDescription("Space: All spaces. Tap or slide to pick one of 2.").assertExists()

        rule.onNodeWithText("Focus").performClick()
        rule.onNodeWithContentDescription("All, selected").assertExists()
        rail().performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(sid(0), data.store.sharedSpaceScope)
        rule.onNodeWithContentDescription("All").performClick()
        assertNull(data.store.sharedSpaceScope)
        rule.onNodeWithText("Work task").assertExists()
    }

    @Test fun addUsesTheBareDotsWithoutAllSpacesAndKeepsTheDraftWhenChangingSpace() {
        val data = TestData()
        val work = data.store.addSpace("Work", 0)
        data.store.sharedSpaceNavigation = true
        val draft = CaptureState().apply { text = TextFieldValue("Keep this draft") }
        rule.setContent { CaptureScreen(data, draft, Toaster(), onNav = {}, onOpenProfile = {}) }
        rule.onNodeWithContentDescription("Space: Personal, 1 of 2. Tap or slide to change.").assertExists()
        rail().performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithContentDescription("Space: Work, 2 of 2. Tap or slide to change.").assertExists()
        assertEquals(work, data.store.space)
        assertEquals(work, data.store.notesSpace)
        assertEquals(work, data.store.tasksSpace)
        assertEquals("Keep this draft", draft.text.text)
        rail().performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(sid(0), data.store.space)
        rule.onAllNodes(hasContentDescription("All spaces", substring = true)).assertCountEquals(0)
    }

    @Test fun theDotsStayInThePlaceTheyHaveOnAddWhenTheTabChanges() {
        val data = TestData()
        data.store.addSpace("Work", 0)
        data.store.addSpace("Third", 1)
        data.store.sharedSpaceNavigation = true
        var tab by mutableStateOf(NavTab.Add)
        rule.setContent {
            when (tab) {
                NavTab.Add -> CaptureScreen(data, CaptureState(), Toaster(), onNav = { tab = it }, onOpenProfile = {})
                NavTab.Tasks -> TasksScreen(data, Toaster(), onNav = { tab = it })
                NavTab.Notes -> NotesScreen(data, onNav = { tab = it }, onOpenNote = {})
                else -> FocusScreen(data, Toaster(), onNav = { tab = it })
            }
        }
        val onAdd = rail().fetchSemanticsNode().boundsInRoot
        // at the middle of the screen, as in the overviews, and not pushed down by Add's own room
        assertEquals(rule.onRoot().fetchSemanticsNode().boundsInRoot.center.y, onAdd.center.y, 0.5f)
        for (overview in listOf(NavTab.Tasks, NavTab.Notes, NavTab.Focus)) {
            tab = overview
            rule.waitForIdle()
            val there = rail().fetchSemanticsNode().boundsInRoot
            assertEquals("$overview left", onAdd.left, there.left, 0.5f)
            assertEquals("$overview right", onAdd.right, there.right, 0.5f)
            assertEquals("$overview top", onAdd.top, there.top, 0.5f)
            assertEquals("$overview bottom", onAdd.bottom, there.bottom, 0.5f)
        }
    }

    @Test fun withLessRoomTheDotsStayInItAboveWhatIsUnderThem() {
        // as on Add with the keyboard up: the room ends above the middle of the screen (450dp)
        rule.setContent {
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxWidth().height(300.dp)) {
                    SpaceDots(3, 0, Color.Black, listOf("A", "B", "C"), {},
                        Modifier.align(Alignment.CenterEnd).spaceDotsPlace(bare = true, bottom = 100.dp))
                }
            }
        }
        val dots = rail().fetchSemanticsNode().boundsInRoot
        assertEquals(200f, dots.bottom, 0.5f)
        assertEquals(84f, dots.height, 0.5f)
    }

    @Test fun swipesOutsideTheAddDotsDoNotChangeSpaceOrOpenSearch() {
        val data = TestData()
        data.store.addSpace("Work", 0)
        data.store.sharedSpaceNavigation = true
        var openedSearch = 0
        rule.setContent { CaptureScreen(data, CaptureState(), Toaster(), onNav = { if (it == NavTab.Search) openedSearch++ }, onOpenProfile = {}) }
        rule.onRoot().performTouchInput {
            swipe(Offset(width * 0.2f, height * 0.7f), Offset(width * 0.2f, height * 0.35f), 500)
        }
        assertEquals(sid(0), data.store.space)
        rule.onRoot().performTouchInput {
            swipe(Offset(width * 0.2f, height * 0.35f), Offset(width * 0.2f, height * 0.7f), 500)
        }
        assertEquals(sid(0), data.store.space)
        rule.onRoot().performTouchInput {
            swipe(Offset(width * 0.15f, height * 0.4f), Offset(width * 0.8f, height * 0.4f), 500)
        }
        assertEquals(0, openedSearch)
        rule.onNodeWithText("Search").performClick()
        assertEquals(1, openedSearch)
    }

    @Test fun onAddTheHandlesOfAListAreNotUnderTheDots() {
        val data = TestData()
        data.store.addSpace("Work", 0)
        data.store.sharedSpaceNavigation = true
        val draft = CaptureState().apply {
            isNote = true
            isList = true
            list = ListDraft("- [ ] Milk\n- [ ] Bread")
        }
        rule.setContent { CaptureScreen(data, draft, Toaster(), onNav = {}, onOpenProfile = {}) }
        val dots = rail().fetchSemanticsNode().boundsInRoot
        val handle = rule.onNodeWithContentDescription("Move Milk").fetchSemanticsNode().boundsInRoot
        assertTrue("handle $handle under the dots $dots", handle.right <= dots.left)
    }

    @Test fun withTheSameSpaceOnEveryTabAChipOfNotesMovesTasksAndAdd() {
        val data = TestData()
        val work = data.store.addSpace("Work", 0)
        data.store.addTask(Task(tid(0), sid(0), "Personal task", day = inDays(0)))
        data.store.addTask(Task(tid(0), work, "Work task", day = inDays(0)))
        data.store.syncSpaces = true
        var tab by mutableStateOf(NavTab.Notes)
        rule.setContent {
            when (tab) {
                NavTab.Notes -> NotesScreen(data, onNav = { tab = it }, onOpenNote = {})
                else -> TasksScreen(data, Toaster(), onNav = { tab = it })
            }
        }
        // the chips stay: no dots of the Labs
        rule.onAllNodes(hasContentDescription("Space:", substring = true)).assertCountEquals(0)
        rule.onNodeWithContentDescription("Work").performClick()
        rule.onNodeWithContentDescription("Work, selected").assertExists()
        rule.waitUntil { data.store.space == work }
        rule.onNodeWithText("Tasks").performClick()
        rule.onNodeWithContentDescription("Work, selected").assertExists()
        rule.onNodeWithText("Work task").assertExists()
        rule.onAllNodesWithText("Personal task").assertCountEquals(0)
        // All on Tasks is All on Notes too
        rule.onNodeWithContentDescription("All").performClick()
        rule.onNodeWithText("Notes").performClick()
        rule.onNodeWithContentDescription("All, selected").assertExists()
        assertEquals(work, data.store.space) // Add keeps the last space
    }

    @Test fun theSwitchInProfileAlignsTheTabsOnAddsSpace() {
        val data = TestData()
        val work = data.store.addSpace("Work", 0)
        data.store.space = work
        data.store.selectSpaceScope(null) // Notes and Tasks on All, Add on Work
        data.store.notesSpace = sid(0)
        kotlinx.coroutines.runBlocking { data.container.settings.updateSettings { it.copy(syncSpaces = true) } }
        assertTrue(data.store.syncSpaces)
        assertEquals(work, data.store.notesSpace)
        assertEquals(work, data.store.tasksSpace)
    }

    @Test fun theTrialIsAbsentUntilEnabled() {
        val data = TestData()
        rule.setContent { NotesScreen(data, onNav = {}, onOpenNote = {}) }
        rule.onAllNodes(hasContentDescription("Space:", substring = true)).assertCountEquals(0)
        rule.onNodeWithContentDescription("All, selected").assertExists()
    }
}
