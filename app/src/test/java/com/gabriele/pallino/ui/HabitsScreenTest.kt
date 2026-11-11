package com.gabriele.pallino.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.gabriele.pallino.data.*
import com.gabriele.pallino.logic.DayFilter
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import com.gabriele.pallino.ui.tasks.TaskEditor

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class HabitsScreenTest {
    @get:Rule val rule = createComposeRule()

    @Test fun completingAHabitLeavesTodayAndUndoRestoresItsDateAndStats() {
        val data = TestData()
        val t = data.store.addTask(Task(tid(0), sid(0), "Read", day = inDays(0), recurrence = Recurrence()))
        data.store.taskFilters = data.store.taskFilters.copy(day = DayFilter.Today)
        val toaster = Toaster()
        rule.setContent { TasksScreen(data, toaster, onNav = {}) }
        rule.onNodeWithContentDescription("Complete: Read").performSemanticsAction(SemanticsActions.OnClick)
        rule.onAllNodesWithText("Read").assertCountEquals(0)
        assertEquals(inDays(1), data.store.task(t.id)!!.day)
        assertFalse(data.store.task(t.id)!!.done)
        assertEquals(1, data.store.task(t.id)!!.habit.total)
        rule.runOnIdle { toaster.action!!.second() }
        rule.onNodeWithText("Read").assertExists()
        assertEquals(t, data.store.task(t.id))
    }

    @Test fun editorCanSetACustomCompletionCadence() {
        val data = TestData()
        val t = data.store.addTask(Task(tid(0), sid(0), "Water plants"))
        var saved: Task? = null
        rule.setContent { TaskEditor(t, emptyList(), emptyList(), onSave = { saved = it }, onCancel = {}, spaces = Spaces.toList()) }
        rule.onNodeWithContentDescription("Daily").performScrollTo().performClick()
        rule.onNodeWithText("Repeat every N day(s)").performScrollTo().performTextReplacement("3")
        rule.onNodeWithContentDescription("Completion date").performScrollTo().performClick()
        rule.onNodeWithText("Save").performClick()
        assertEquals(Recurrence(RepeatUnit.Day, 3, true), saved!!.recurrence)
        assertNotNull(saved!!.day)
    }
}
