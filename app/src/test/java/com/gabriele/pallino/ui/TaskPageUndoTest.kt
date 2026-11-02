package com.gabriele.pallino.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import com.gabriele.pallino.data.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A task deleted from its page comes back with the toast's Undo, from the trash in the database. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class TaskPageUndoTest {
    @get:Rule val rule = createComposeRule()

    @Test fun undoPutsADeletedTaskBack() {
        val data = TestData()
        val task = data.store.addTask(Task(tid(0), sid(0), "Undo me"))
        val toaster = Toaster()
        var back = 0
        rule.setContent { TaskScreen(data, task.id, toaster, onBack = { back++ }) }
        rule.onNodeWithContentDescription("Delete task").performClick()
        rule.waitUntil(3_000) { toaster.action != null }
        assertNull(data.store.task(task.id))
        rule.runOnIdle { toaster.action!!.second() }
        rule.waitUntil(3_000) { data.store.task(task.id) != null }
        assertEquals("Undo me", data.store.task(task.id)!!.title)
    }
}
