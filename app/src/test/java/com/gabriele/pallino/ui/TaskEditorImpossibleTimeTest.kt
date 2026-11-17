package com.gabriele.pallino.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.inDays
import com.gabriele.pallino.data.sid
import com.gabriele.pallino.data.tid
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import com.gabriele.pallino.ui.tasks.TaskEditor

/** A time that can't be, saved before it was refused: the task's page lets you put a real one. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class TaskEditorImpossibleTimeTest {
    @get:Rule val rule = createComposeRule()

    private fun openPicker(t: Task) {
        rule.setContent { TaskEditor(t, emptyList(), emptyList(), onSave = {}, onCancel = {}, spaces = listOf(Space("Space", 0, id = sid(0)))) }
        rule.onNodeWithText("5:75 PM").performScrollTo().performClick()
        rule.onNodeWithText("Set").assertExists()
    }

    @Test fun thePickerOfItsTimeOpens() = openPicker(Task(tid(1), sid(0), "Saved", day = inDays(0), time = "5:75 PM"))

    @Test fun thePickerOfItsDeadlineOpens() = openPicker(Task(tid(1), sid(0), "Saved", deadline = inDays(1), deadlineTime = "5:75 PM"))
}
