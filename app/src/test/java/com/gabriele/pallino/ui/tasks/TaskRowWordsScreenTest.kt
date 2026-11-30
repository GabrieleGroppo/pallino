package com.gabriele.pallino.ui.tasks

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.TestData
import com.gabriele.pallino.data.inDays
import com.gabriele.pallino.data.sid
import com.gabriele.pallino.data.tid
import com.gabriele.pallino.logic.deadlineLabel
import com.gabriele.pallino.ui.TasksScreen
import com.gabriele.pallino.ui.Toaster
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A task's row in Tasks: what tells it apart, as icons and values, without its description or the words for them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class TaskRowWordsScreenTest {
    @get:Rule val rule = createComposeRule()

    @Test fun aRowHasNoDescriptionAndSaysItsDeadlinePriorityAndParentWithIcons() {
        val data = TestData().apply {
            // done, so not in the list: the step shows on its own, saying what it is part of
            store.addTask(Task(tid(0), sid(0), "Charity dinner", day = inDays(0), done = true))
        }
        val dinner = data.store.tasks.single()
        val main = Task(
            tid(0), sid(0), "Choose the main", desc = "Ask Luca about the vegetarian one", day = inDays(0),
            deadline = inDays(1), deadlineTime = "5:00 PM", prio = 2, parentId = dinner.id,
        )
        data.store.addTask(main)
        rule.setContent { TasksScreen(data, Toaster(), onNav = {}) }
        rule.onNodeWithText("Choose the main").assertExists()
        rule.onAllNodesWithText("Ask Luca", substring = true).assertCountEquals(0)
        rule.onAllNodesWithText("Deadline", substring = true).assertCountEquals(0)
        rule.onAllNodesWithText("Subtask of", substring = true).assertCountEquals(0)
        // read out whole
        rule.onNodeWithContentDescription("Deadline " + deadlineLabel(main)).assertExists()
        rule.onNodeWithContentDescription("!! High").assertExists()
        rule.onNodeWithContentDescription("Subtask of “Charity dinner”").assertExists()
    }
}
