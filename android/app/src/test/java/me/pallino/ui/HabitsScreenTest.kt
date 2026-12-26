package me.pallino.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import me.pallino.data.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import me.pallino.ui.tasks.TaskEditor

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class HabitsScreenTest {
    @get:Rule val rule = createComposeRule()

    @Test fun completingAHabitMovesItAndUndoRestoresItsDateAndStats() {
        val data = TestData()
        val t = data.store.addTask(Task(tid(0), sid(0), "Read", day = inDays(0), recurrence = Recurrence()))
        val toaster = Toaster()
        rule.setContent { FocusScreen(data, toaster) }
        rule.onNodeWithText("Only what can’t wait").assertExists()
        rule.onNodeWithContentDescription("Done: Read").performSemanticsAction(SemanticsActions.OnClick)
        rule.onAllNodesWithText("Only what can’t wait").assertCountEquals(0)
        assertEquals(inDays(1), data.store.task(t.id)!!.day)
        assertFalse(data.store.task(t.id)!!.done)
        assertEquals(1, data.store.task(t.id)!!.habit.total)
        rule.runOnIdle { toaster.action!!.second() }
        rule.onNodeWithText("Only what can’t wait").assertExists()
        assertEquals(t, data.store.task(t.id))
    }

    @Test fun editorCanSetACustomCompletionCadence() {
        val data = TestData()
        val t = data.store.addTask(Task(tid(0), sid(0), "Water plants"))
        var saved: Task? = null
        rule.setContent { TaskEditor(t, emptyList(), onSave = { saved = it }, onCancel = {}, spaces = Spaces.toList()) }
        rule.onNodeWithContentDescription("Daily").performScrollTo().performClick()
        rule.onNodeWithText("Repeat every N day(s)").performScrollTo().performTextReplacement("3")
        rule.onNodeWithContentDescription("Completion date").performScrollTo().performClick()
        rule.onNodeWithText("Save").performClick()
        assertEquals(Recurrence(RepeatUnit.Day, 3, true), saved!!.recurrence)
        assertNotNull(saved!!.day)
    }
}
