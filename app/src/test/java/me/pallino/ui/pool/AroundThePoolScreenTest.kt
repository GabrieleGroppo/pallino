package me.pallino.ui.pool

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasTextExactly
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import me.pallino.MainActivity
import me.pallino.PallinoApp
import me.pallino.data.demoStore
import me.pallino.data.local.RoomPersistence
import me.pallino.data.store
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The pages around the pool in the real app, on the demo's data, which has notes and tags: none of them speaks of either. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AroundThePoolScreenTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<PallinoApp>()

    private fun withTheDemo(test: (ActivityScenario<MainActivity>) -> Unit) {
        runBlocking { app.awaitOpen() }
        demoStore(RoomPersistence(app.database))
        app.store.firstName = "Ada"
        ActivityScenario.launch(MainActivity::class.java).use(test)
    }

    private fun shows(text: String) {
        rule.waitUntil(10_000) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        rule.waitForIdle()
    }

    private fun isTasksOnly() = listOf("note", "notes", "Tags", "Navigation bar", "Pull down for the path").forEach { word ->
        val whole = Regex("\\b$word\\b")
        val said = rule.onAllNodesWithText(word, substring = true).fetchSemanticsNodes().mapNotNull { n -> n.config.firstOrNull { it.key.name == "Text" }?.value?.toString() }.filter { whole.containsMatchIn(it) }
        assert(said.isEmpty()) { "speaks of $word: $said" }
    }

    /** With PALLINO_SHOTS=<folder> in the environment, the screen as it is: a PNG in that folder, to look at. */
    private fun ActivityScenario<MainActivity>.shot(name: String) {
        val dir = System.getenv("PALLINO_SHOTS")?.let(::File) ?: return
        rule.waitForIdle()
        onActivity { a ->
            val view = a.window.decorView
            val image = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(image))
            File(dir, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test fun theTimelineIsAFingerAwayAndGivesItBack() = withTheDemo { app ->
        rule.goFromPool("Timeline")
        isTasksOnly()
        app.shot("12-timeline")
        // the spaces are at the bottom here too: the others' tasks are still at their time, faint
        rule.onNodeWithContentDescription("Space: All spaces").performClick()
        rule.onNode(hasTextExactly("University") and hasClickAction()).performClick()
        rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("Space: University").fetchSemanticsNodes().isNotEmpty() }
        rule.waitForIdle()
        app.shot("12-timeline-space")
        rule.onNodeWithContentDescription("Space: University").performClick()
        rule.onNodeWithText("All spaces").performClick()
        // no path at the top, and the tasks are where they were
        rule.onAllNodesWithText("~/", substring = true).assertCountEquals(0)
        rule.onNodeWithContentDescription("Back to the tasks").performClick()
        rule.onPool()
    }

    @Test fun aNoteOpensFromTheNotesBesideTheTasksAndGivesThemBack() = withTheDemo { app ->
        rule.onPool()
        rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("Done: ", substring = true).fetchSemanticsNodes().isNotEmpty() }
        // from the middle of the page: the finger is on a task
        rule.onNode(isRoot()).performTouchInput { swipe(Offset(width * 0.8f, height * 0.5f), Offset(width * 0.05f, height * 0.5f), 250) }
        rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("Write a note, or find one").fetchSemanticsNodes().isNotEmpty() }
        rule.waitUntil(10_000) { rule.onAllNodes(hasText("Federated learning", substring = true) and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }
        rule.waitForIdle()
        app.shot("19-notes-demo")
        rule.onAllNodes(hasText("Federated learning", substring = true) and hasClickAction()).onFirst().performClick()
        rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("Write a note, or find one").fetchSemanticsNodes().isEmpty() }
        rule.waitForIdle()
        app.shot("19-note-open")
        app.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("Write a note, or find one").fetchSemanticsNodes().isNotEmpty() }
        rule.waitForIdle()
        app.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        rule.onPool()
    }

    @Test fun theSpacesHaveANameAtTheTopAndSpeakOfTasksOnly() = withTheDemo { app ->
        rule.onPool()
        rule.onNodeWithContentDescription("Profile").performClick()
        shows("Spaces and people")
        isTasksOnly()
        // which Pallino it is, over the page
        rule.onNodeWithText("About").performScrollTo().performClick()
        shows("Your data on this device")
        rule.onAllNodesWithText("Version ", substring = true).onFirst().assertExists()
        app.shot("20-about")
        rule.onNodeWithText("Done").performClick()
        rule.waitUntil(10_000) { rule.onAllNodesWithText("Your data on this device").fetchSemanticsNodes().isEmpty() }
        rule.onNodeWithText("Spaces and people").performClick()
        rule.waitUntil(10_000) { rule.onAllNodesWithText("open task", substring = true).fetchSemanticsNodes().isNotEmpty() }
        rule.onNode(hasText("Spaces") and isHeading()).assertIsDisplayed()
        isTasksOnly()
        app.shot("13-spaces")
        rule.onNodeWithContentDescription("Back").performClick()
        shows("Profile and settings")
    }

    @Test fun theDetailsOfATaskSpeakOfNeither() = withTheDemo { app ->
        rule.onPool()
        rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("Done: ", substring = true).fetchSemanticsNodes().isNotEmpty() }
        rule.onAllNodesWithText("Finalize charity dinner menu", substring = true).onFirst().performClick()
        shows("Details")
        rule.onNode(hasText("Details") and hasClickAction()).performClick()
        rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("Edit", substring = true).fetchSemanticsNodes().isNotEmpty() }
        isTasksOnly()
        app.shot("14-details")
    }

    @Test fun theNotesAreOneRowOfTheSettings() = withTheDemo { app ->
        rule.goFromPool("Profile and settings")
        shows("Open notes")
        rule.onAllNodesWithText("Navigation bar").assertCountEquals(0)
        app.shot("15-settings")
        rule.onNodeWithText("Open notes").performScrollTo()
        app.shot("16-settings-notes")
    }
}
