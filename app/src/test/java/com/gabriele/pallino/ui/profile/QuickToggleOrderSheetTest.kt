package com.gabriele.pallino.ui.profile

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.gabriele.pallino.data.TestData
import com.gabriele.pallino.data.settings.QuickToggle
import com.gabriele.pallino.data.settings.QuickToggleOrder
import com.gabriele.pallino.ui.capture.AddMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class QuickToggleOrderSheetTest {
    @get:Rule val rule = createComposeRule()

    @Test fun theArrowsMoveAToggleAndThePreviewSaysWhatComesFirst() {
        val data = TestData()
        var order by mutableStateOf(data.store.quickToggleOrder)
        var dismissed = false
        rule.setContent {
            QuickToggleOrderSheet(order, underText = true, shortcuts = true, onChange = {
                data.store.quickToggleOrder = it
                order = data.store.quickToggleOrder
            }, onDismiss = { dismissed = true })
        }
        // tasks, text notes and bookmarks start with Project and Date
        rule.onAllNodesWithText("Project · Date").assertCountEquals(3)
        rule.onNodeWithContentDescription("Move Style up").assertIsNotEnabled()

        repeat(3) { rule.onNodeWithContentDescription("Move Priority up").performClick() }
        assertEquals(QuickToggle.Priority, data.store.quickToggleOrder.order.first())
        // a task shows Priority first; a note and a list don't have it
        rule.onNodeWithText("Priority · Project").assertExists()
        rule.onAllNodesWithText("Project · Date").assertCountEquals(2)
        rule.onNodeWithText("Style · Project").assertExists()

        rule.onNodeWithText("Reset").performClick()
        assertEquals(QuickToggleOrder(), data.store.quickToggleOrder)
        rule.onNodeWithText("Done").performClick()
        assertTrue(dismissed)
    }

    @Test fun eachModeShowsTheFirstTwoItHasOfThoseTurnedOn() {
        val order = QuickToggleOrder(listOf(QuickToggle.Todo, QuickToggle.Repeat))
        assertEquals(listOf(QuickToggle.Repeat, QuickToggle.Project), firstRow(order, AddMode.Task))
        assertEquals(listOf(QuickToggle.Todo, QuickToggle.Project), firstRow(order, AddMode.Note))
        assertEquals(listOf(QuickToggle.Style, QuickToggle.Project), firstRow(order, AddMode.List))
        assertEquals(listOf(QuickToggle.Project, QuickToggle.Date), firstRow(order, AddMode.Bookmark))
        // Project and Style off: the shortcuts come up
        assertEquals(listOf(QuickToggle.Repeat, QuickToggle.Date), firstRow(order, AddMode.Task, underText = false))
        assertEquals(emptyList<QuickToggle>(), firstRow(order, AddMode.List, underText = false, shortcuts = false))
        assertEquals("To-do, Repeat, Style…", quickToggleOrderSummary(order))
    }
}
