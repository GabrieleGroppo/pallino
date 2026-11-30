package com.gabriele.pallino.ui

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.gabriele.pallino.MainActivity
import com.gabriele.pallino.PallinoApp
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.store
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The real app, its Activity destroyed and made again as when the phone turns or the system's theme changes. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class ScreenBuiltAgainTest {
    @get:Rule val rule = createEmptyComposeRule()

    private fun onANote(test: (ActivityScenario<MainActivity>) -> Unit) {
        val store = ApplicationProvider.getApplicationContext<PallinoApp>().store
        store.firstName = "Ada"
        store.addNote(Note(NoteId.new(), store.space, "A note", "Its words"))
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            shows("Notes")
            rule.onNodeWithText("Notes").performClick()
            described("A note")
            rule.onNodeWithContentDescription("A note").performClick()
            // its page: the card shows its words too, as a note has no title over them
            rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("Edit").fetchSemanticsNodes().isNotEmpty() }
            shows("Its words")
            test(scenario)
        }
    }

    /** The app reads its database off this thread, where the test rule doesn't wait for it. */
    private fun shows(text: String) = rule.waitUntil(10_000) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    /** A note's card, by its name (what TalkBack calls it: it isn't shown over the text). */
    private fun described(name: String) = rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription(name).fetchSemanticsNodes().isNotEmpty() }

    private fun ActivityScenario<MainActivity>.builtAgain() {
        recreate()
        rule.waitForIdle()
    }

    @Test fun aNoteStaysOpenAndBackGoesWhereItWent() = onANote { scenario ->
        scenario.builtAgain()
        shows("Its words")
        rule.onNodeWithContentDescription("Back").performClick()
        described("A note")
        rule.onAllNodesWithContentDescription("Back").assertCountEquals(0)
    }

    @Test fun whatIsBeingEditedStaysBeingEdited() = onANote { scenario ->
        rule.onNodeWithContentDescription("Edit").performClick()
        rule.onNodeWithContentDescription("Preview").assertExists()
        scenario.builtAgain()
        rule.onNodeWithContentDescription("Preview").assertExists()
    }

    @Test fun whatWasLeftForThePreviewStaysThere() = onANote { scenario ->
        rule.onNodeWithContentDescription("Edit").performClick()
        rule.onNodeWithContentDescription("Preview").performClick()
        scenario.builtAgain()
        rule.onNodeWithContentDescription("Edit").assertExists()
    }
}
