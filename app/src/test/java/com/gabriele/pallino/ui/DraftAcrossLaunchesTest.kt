package com.gabriele.pallino.ui

import com.gabriele.pallino.data.TASKS_FIRST
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.gabriele.pallino.MainActivity
import com.gabriele.pallino.PallinoApp
import com.gabriele.pallino.data.capture.CaptureDraft
import com.gabriele.pallino.data.store
import kotlinx.coroutines.runBlocking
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

    /** The + over Tasks, where the app opens. */
    private fun openAdd() {
        rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("Add").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithContentDescription("Add").performClick()
    }

    @Test fun addOpensWithTheNoteLeftOnIt() {
        app.store.firstName = "Ada"
        app.store.navigation = TASKS_FIRST
        runBlocking { drafts.write(left) }
        ActivityScenario.launch(MainActivity::class.java).use {
            openAdd()
            // the title an earlier version kept apart leads the text, as notes have none any more
            rule.waitUntil(10_000) { rule.onAllNodesWithText("# Unfinished\n\nWords left behind").fetchSemanticsNodes().isNotEmpty() }
        }
    }

    @Test fun erasingTheDataTakesTheDraftWithIt() {
        app.store.firstName = "Ada"
        app.store.navigation = TASKS_FIRST
        runBlocking { drafts.write(left) }
        ActivityScenario.launch(MainActivity::class.java).use {
            openAdd()
            rule.waitUntil(10_000) { rule.onAllNodesWithText("Words left behind", substring = true).fetchSemanticsNodes().isNotEmpty() }
            runBlocking { app.container.transfer.eraseAll() }
            // asking for the nodes lets the app's main thread go on: reading the file alone wouldn't
            rule.waitUntil(10_000) { rule.onAllNodesWithText("Welcome", substring = true).fetchSemanticsNodes().isNotEmpty() && runBlocking { drafts.read() } == null }
            rule.onAllNodesWithText("Words left behind", substring = true).assertCountEquals(0)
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
