package com.gabriele.pallino.ui.capture

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.gabriele.pallino.MainActivity
import com.gabriele.pallino.NewTask
import com.gabriele.pallino.PallinoApp
import com.gabriele.pallino.data.capture.CaptureDraft
import com.gabriele.pallino.data.store
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The real app, opened by the launcher's New task shortcut or the widget. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class NewTaskScreenTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<PallinoApp>()

    private fun shows(text: String) = rule.waitUntil(10_000) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    @Test fun addOpensForATaskReadyToWrite() {
        app.store.firstName = "Ada"
        ActivityScenario.launch<MainActivity>(NewTask.intent(app)).use {
            shows("What needs doing?")
            rule.waitUntil(10_000) { rule.onAllNodes(hasSetTextAction() and isFocused()).fetchSemanticsNodes().isNotEmpty() }
        }
    }

    @Test fun aNoteBeingWrittenStaysAsItIs() {
        app.store.firstName = "Ada"
        runBlocking { app.container.drafts!!.write(CaptureDraft(isNote = true, title = "Unfinished", body = "Words left behind")) }
        ActivityScenario.launch<MainActivity>(NewTask.intent(app)).use {
            // the title an earlier version kept apart leads the text, as notes have none any more
            shows("# Unfinished\n\nWords left behind")
        }
    }
}
