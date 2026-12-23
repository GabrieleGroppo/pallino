package me.pallino.ui.capture

import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithContentDescription
import me.pallino.ui.pool.onPoolLine
import me.pallino.ui.pool.goFromPool
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import me.pallino.MainActivity
import me.pallino.NewTask
import me.pallino.PallinoApp
import me.pallino.data.capture.CaptureDraft
import me.pallino.data.store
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

    @Test fun theLineIsReadyToWriteTheTask() {
        app.store.firstName = "Ada"
        ActivityScenario.launch<MainActivity>(NewTask.intent(app)).use { rule.onPoolLine() }
    }

    @Test fun aNoteBeingWrittenStaysAsItIs() {
        app.store.firstName = "Ada"
        val left = CaptureDraft(isNote = true, title = "Unfinished", body = "Words left behind")
        runBlocking { app.container.drafts!!.write(left) }
        ActivityScenario.launch<MainActivity>(NewTask.intent(app)).use {
            rule.onPoolLine()
            rule.goFromPool("Notes")
            rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("Add").fetchSemanticsNodes().isNotEmpty() }
            rule.onNodeWithContentDescription("Add").performClick()
            // the title an earlier version kept apart leads the text, as notes have none any more
            rule.waitUntil(10_000) { rule.onAllNodesWithText("# Unfinished\n\nWords left behind").fetchSemanticsNodes().isNotEmpty() }
        }
    }
}
