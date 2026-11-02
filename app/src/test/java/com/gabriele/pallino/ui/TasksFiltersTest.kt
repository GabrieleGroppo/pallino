package com.gabriele.pallino.ui

import com.gabriele.pallino.data.demoData
import com.gabriele.pallino.data.sid
import com.gabriele.pallino.data.tid
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import com.gabriele.pallino.data.demoStore
import org.junit.Assert.assertNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Tasks hides completed tasks until they are asked for, and the choice stays. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class TasksFiltersTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun completedTasksStayHiddenUntilShown() {
        val data = demoData()
        val toaster = Toaster()
        rule.setContent { TasksScreen(data, toaster, onNav = {}) }
        // "Chapters 4–5" is done in the demo
        rule.onAllNodesWithText("Chapters 4–5").assertCountEquals(0)
        rule.onNodeWithContentDescription("Filters").assertExists() // the dot is off: this is how Tasks starts

        // ticked, a task leaves the list; Undo brings it back (ticked as TalkBack does: under Robolectric a touch
        // doesn't reach the rows of this list, with the old swipe row as with the new one)
        rule.onNodeWithContentDescription("Complete: Buy a birthday gift for Marta").performSemanticsAction(SemanticsActions.OnClick)
        rule.onAllNodesWithText("Buy a birthday gift for Marta").assertCountEquals(0)
        assertEquals("“Buy a birthday gift for Marta” done", toaster.message)
        toaster.action!!.second()
        rule.onNodeWithText("Buy a birthday gift for Marta").assertExists()
        assertFalse(data.store.task(tid(8))!!.done)

        // shown on purpose, they stay shown
        rule.onNodeWithContentDescription("Filters").performClick()
        rule.onNodeWithContentDescription("Hide completed, on", useUnmergedTree = true).performScrollTo().performClick()
        assertFalse(data.store.taskFilters.hideDone)
        rule.onNodeWithText("Show ${data.store.tasks.size} tasks").performClick()
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Chapters 4–5"))
        rule.onNodeWithText("Chapters 4–5").assertExists()
        rule.onNodeWithContentDescription("Filters (active)").assertExists()
    }

    @Test
    fun theSpaceAndFiltersAreThoseLeft() {
        val data = demoData()
        data.store.tasksSpace = sid(2)
        data.store.taskFilters = data.store.taskFilters.copy(prio = 1)
        rule.setContent { TasksScreen(data, Toaster(), onNav = {}) }
        rule.onNodeWithContentDescription("Rotaract, selected").assertExists()
        rule.onNodeWithText("Finalize charity dinner menu").assertExists() // !!! in Rotaract
        rule.onAllNodesWithText("Send sponsor reminder emails").assertCountEquals(0) // !!
        rule.onNodeWithContentDescription("All").performClick()
        assertNull(data.store.tasksSpace)
        assertTrue(data.store.taskFilters.prio == 1) // a filter that isn't of a space stays
    }
}
