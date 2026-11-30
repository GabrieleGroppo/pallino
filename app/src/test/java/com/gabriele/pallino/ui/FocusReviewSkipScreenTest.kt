package com.gabriele.pallino.ui

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.geometry.Offset
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.TestData
import com.gabriele.pallino.data.inDays
import com.gabriele.pallino.data.sid
import com.gabriele.pallino.data.tid
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class FocusReviewSkipScreenTest {
    @get:Rule val rule = createComposeRule()

    private fun TestData.task(title: String) = store.tasks.first { it.title == title }

    private fun today(): TestData = TestData().apply {
        store.addTask(Task(tid(0), sid(0), "Write the report", day = inDays(0), prio = 1))
        store.addTask(Task(tid(0), sid(0), "Call the bank", day = inDays(0), prio = 2))
        store.addTask(Task(tid(0), sid(0), "Water the plants", day = inDays(0), prio = 3))
    }

    @Test fun aSkippedTaskIsLeftAsItIsAndComesBackAfterTheOthers() {
        val data = today()
        val report = data.task("Write the report")
        rule.setContent { FocusScreen(data, Toaster(), onNav = {}) }
        rule.onNodeWithText("Review today").performClick()
        rule.onNodeWithText("1 of 3").assertExists()

        rule.onNodeWithContentDescription("Skip").performClick()
        rule.onAllNodesWithText("1 of 3").assertCountEquals(0)
        rule.onNodeWithText("3 of 3").assertExists()
        // nothing changed in it: still today, still open
        assertEquals(report, data.task("Write the report"))

        rule.onNodeWithContentDescription("Done").performClick()
        rule.onNodeWithContentDescription("Done").performClick()
        rule.onNodeWithText("1 task skipped").assertExists()
        rule.onNodeWithText("2 done · 0 moved to tomorrow · 0 discarded").assertExists()

        rule.onNodeWithText("Review skipped").performClick()
        rule.onNodeWithText("Skipped, most important first").assertExists()
        rule.onNodeWithText("1 of 1").assertExists()
        rule.onNodeWithText("Write the report").assertExists()
        rule.onNodeWithText("Why it’s #1").assertExists()
        rule.onNodeWithContentDescription("Done").performClick()
        rule.onNodeWithText("All clear for today").assertExists()
        assertTrue(data.store.tasks.all { it.done })
    }

    @Test fun swipingDownSkipsAndUndoBringsTheCardBack() {
        val data = today()
        rule.setContent { FocusScreen(data, Toaster(), onNav = {}) }
        rule.onNodeWithText("Review today").performClick()
        rule.onNodeWithText("Write the report").performTouchInput { swipe(start = center, end = center + Offset(0f, 600f), durationMillis = 300) }
        rule.onAllNodesWithText("1 of 3").assertCountEquals(0)
        rule.onNodeWithText("Undo").performClick()
        rule.onNodeWithText("1 of 3").assertExists()
        assertFalse(data.task("Write the report").done)

        // skipping all of them ends the pass with the three still to do, and Back to Focus leaves them there
        repeat(3) { rule.onNodeWithContentDescription("Skip").performClick() }
        rule.onNodeWithText("3 tasks skipped").assertExists()
        rule.onNodeWithText("Back to Focus").performClick()
        rule.onNodeWithText("Review today").assertExists()
        assertTrue(data.store.tasks.none { it.done })
        assertEquals(listOf(inDays(0)), data.store.tasks.map { it.day }.distinct())
    }
}
