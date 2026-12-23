package me.pallino.ui

import me.pallino.ui.pool.goFromPool
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import me.pallino.MainActivity
import me.pallino.PallinoApp
import me.pallino.data.Note
import me.pallino.data.NoteId
import me.pallino.data.store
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
            rule.goFromPool("Notes")
            described("A note")
            rule.onNodeWithContentDescription("A note").performClick()
            // its page: the card shows its words too, as a note has no title over them
            rule.waitUntil(10_000) { rule.notePageShown() }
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
        rule.onNode(hasText("Notes") and isHeading()).assertExists()
    }

    @Test fun whatIsBeingEditedStaysBeingEdited() = onANote { scenario ->
        rule.startWriting()
        rule.onNodeWithContentDescription(LOCK).assertExists()
        scenario.builtAgain()
        rule.onNodeWithContentDescription(LOCK).assertExists()
    }

    @Test fun whatWasLeftForThePreviewStaysThere() = onANote { scenario ->
        rule.startWriting()
        rule.lockNote()
        scenario.builtAgain()
        rule.onNodeWithContentDescription(UNLOCK).assertExists()
    }
}
