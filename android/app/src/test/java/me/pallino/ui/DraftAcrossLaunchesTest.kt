package me.pallino.ui

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import me.pallino.MainActivity
import me.pallino.PallinoApp
import me.pallino.data.capture.CaptureDraft
import me.pallino.data.store
import kotlinx.coroutines.runBlocking
import me.pallino.ui.pool.onPool
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The real app, with what a closed one left on disk. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class DraftAcrossLaunchesTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<PallinoApp>()
    private val drafts get() = app.container.drafts!!
    private val left = CaptureDraft(isNote = true, title = "Unfinished", body = "Words left behind")

    /** A version that had Add left them there: nothing opens it any more, and nothing is lost. */
    @Test fun aNoteLeftOnAddIsAmongTheNotesAndATaskOnTheLine() {
        app.store.firstName = "Ada"
        runBlocking { drafts.write(left.copy(task = "Buy milk tomorrow")) }
        ActivityScenario.launch(MainActivity::class.java).use {
            rule.waitUntil(10_000) { rule.onAllNodesWithText("Buy milk tomorrow").fetchSemanticsNodes().isNotEmpty() }
            // the title an earlier version kept apart leads the text, as notes have none any more
            rule.waitUntil(10_000) { app.store.notes.any { n -> n.body == "# Unfinished\n\nWords left behind" } }
            rule.waitUntil(10_000) { runBlocking { drafts.read() } == null }
        }
        // once: opened again, there is one still
        ActivityScenario.launch(MainActivity::class.java).use {
            rule.onPool()
            assertEquals(1, app.store.notes.count { "left behind" in it.body })
        }
    }

    @Test fun withTheDataErasedNothingWrittenStays() {
        runBlocking { drafts.write(left) }
        ActivityScenario.launch(MainActivity::class.java).use {
            rule.waitUntil(10_000) { rule.onAllNodesWithText("Words left behind").fetchSemanticsNodes().isEmpty() && runBlocking { drafts.read() } == null }
        }
        assertEquals(null, runBlocking { drafts.read() })
    }
}
