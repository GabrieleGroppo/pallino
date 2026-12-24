package me.pallino.ui

import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import me.pallino.ui.pool.goFromPool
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
import me.pallino.ui.pool.onPage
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
            shows("Its words")
            rule.onNodeWithText("Its words").performClick()
            rule.waitUntil(10_000) { rule.notePageShown() }
            shows("Its words")
            test(scenario)
        }
    }

    /** The app reads its database off this thread, where the test rule doesn't wait for it. */
    private fun shows(text: String) = rule.waitUntil(10_000) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    private fun ActivityScenario<MainActivity>.builtAgain() {
        recreate()
        rule.waitForIdle()
    }

    @Test fun aNoteStaysOpenAndBackGoesWhereItWent() = onANote { scenario ->
        scenario.builtAgain()
        shows("Its words")
        rule.onNodeWithContentDescription("Back").performClick()
        rule.onPage("Notes")
        shows("Its words")
    }

    @Test fun whatIsBeingEditedStaysBeingEdited() = onANote { scenario ->
        rule.startWriting()
        rule.onNodeWithContentDescription("Note").assertExists()
        scenario.builtAgain()
        rule.onNodeWithContentDescription("Note").assertExists()
    }

    @Test fun aLockedNoteStaysLocked() = onANote { scenario ->
        rule.startWriting()
        rule.lockNote()
        scenario.builtAgain()
        rule.onNodeWithContentDescription("Note").assertExists()
        rule.onNodeWithContentDescription(LOCK).assert(androidx.compose.ui.test.hasStateDescription("On"))
        shows("Its words")
    }
}
