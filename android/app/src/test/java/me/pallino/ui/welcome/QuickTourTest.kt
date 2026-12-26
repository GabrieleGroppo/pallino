package me.pallino.ui.welcome

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import me.pallino.MainActivity
import me.pallino.NewTask
import me.pallino.PallinoApp
import me.pallino.data.store
import me.pallino.ui.pool.goFromPool
import me.pallino.ui.pool.onPool
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class QuickTourTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<PallinoApp>()

    private fun shows(text: String) {
        rule.waitUntil(10_000) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        rule.waitForIdle()
    }

    private fun startOffline(expectTour: Boolean = true) {
        shows("Offline")
        rule.onNodeWithText("Offline").performScrollTo().performClick()
        rule.onNodeWithText("First name").performTextInput("Ada")
        rule.onNodeWithText("Continue offline").performScrollTo().performClick()
        if (expectTour) shows("Start tour")
    }

    private fun ActivityScenario<MainActivity>.shot(name: String) {
        val dir = System.getenv("PALLINO_SHOTS")?.let(::File) ?: return
        dir.mkdirs()
        rule.waitForIdle()
        onActivity {
            val view = it.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            File(dir, "tour-$name.png").outputStream().use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
        }
    }

    @Test fun practiceUsesTheActualTaskOnBothPagesAndLeavesNothingBehind() {
        ActivityScenario.launch(MainActivity::class.java).use { activity ->
            startOffline()
            activity.shot("1-welcome")
            val c = app.container
            val before = runBlocking { Triple(c.tasks.getTasks(), c.notes.getNotes(), c.spaces.getSpaces()) }
            rule.onNodeWithText("Start tour").performClick()
            activity.shot("2-add")
            val line = rule.onNodeWithContentDescription("Write a task, or find anything")
            line.performTextReplacement("Coffee tomorrow at 16 ~15m")
            rule.onNodeWithContentDescription("Make it a task").performClick()
            activity.shot("3-example")
            val field = rule.onNodeWithContentDescription("The new task")
            field.assertTextContains("Coffee tomorrow at 16 ~15m")
            field.performTextReplacement("Coffee")
            rule.onNodeWithContentDescription("Add task").performClick()
            rule.onNodeWithText("Use example").performClick()
            field.assertTextContains("Call Luca tomorrow at 18 ~15m")
            field.performTextReplacement("Coffee tomorrow at 16 ~15m")
            rule.onNodeWithContentDescription("Add task").performClick()
            rule.onNodeWithText("Coffee").assertIsDisplayed()
            activity.shot("4-tasks")
            rule.onNodeWithText("Swipe right for Timeline").performTouchInput { swipeRight() }
            rule.onNodeWithText("Swipe left to return to Tasks").assertIsDisplayed()
            rule.onNodeWithText("Coffee").assertIsDisplayed()
            activity.shot("5-timeline")
            rule.onRoot().performTouchInput { swipeLeft() }
            rule.onNodeWithText("Pull down until Focus opens").assertIsDisplayed()
            rule.onNodeWithText("Choose a hiking trail").assertIsDisplayed()
            activity.shot("5a-pull")
            rule.onRoot().performTouchInput { swipeDown(startY = height * 0.3f, endY = height * 0.8f) }
            rule.onNodeWithText("Only what can’t wait").assertIsDisplayed()
            rule.onNodeWithText("Return library books").assertIsDisplayed()
            rule.onNodeWithText("Choose a hiking trail").assertDoesNotExist()
            activity.shot("5b-focus")
            rule.onNodeWithContentDescription("Done: Return library books").performClick()
            rule.onNodeWithContentDescription("Leave Focus").performClick()
            rule.onNodeWithText("Done").assertIsDisplayed()
            rule.onNodeWithText("Swipe left to find Notes").assertIsDisplayed()
            rule.onRoot().performTouchInput { swipeLeft() }
            rule.onNodeWithText("Study group").assertIsDisplayed()
            activity.shot("6-notes")
            rule.onNodeWithText("Study group").performClick()
            rule.onNodeWithText("Close").performClick()
            rule.onNodeWithContentDescription("Space: All spaces").performClick()
            activity.shot("7-spaces")
            rule.onNode(hasTextExactly("Personal") and hasClickAction()).performClick()
            rule.onNodeWithText("Study group").assertDoesNotExist()
            rule.onNodeWithText("Call with Luca").assertIsDisplayed()
            activity.shot("8-finish")
            rule.onNodeWithText("Finish tour").performClick()
            rule.onPool()
            assertEquals(before, runBlocking { Triple(c.tasks.getTasks(), c.notes.getNotes(), c.spaces.getSpaces()) })
        }
        ActivityScenario.launch(MainActivity::class.java).use { rule.onPool() }
    }

    @Test fun theLauncherShortcutTakesPriorityOverTheTourAfterWelcome() {
        ActivityScenario.launch<MainActivity>(NewTask.intent(app)).use {
            startOffline(expectTour = false)
            rule.waitUntil(10_000) {
                rule.onAllNodesWithContentDescription("The new task").fetchSemanticsNodes().isNotEmpty()
            }
            rule.onNodeWithText("Start tour").assertDoesNotExist()
            rule.onNodeWithContentDescription("The new task").assertIsFocused()
            rule.onNodeWithText("Call Luca", substring = true).assertDoesNotExist()
        }
    }

    @Test fun skippingLastsAndReplayFromProfileCanBeSkippedWhileWriting() {
        ActivityScenario.launch(MainActivity::class.java).use {
            startOffline()
            rule.onNodeWithText("Skip").performClick()
            rule.onPool()
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            rule.goFromPool("Profile and settings")
            shows("Quick tour")
            rule.onNodeWithText("Quick tour").performScrollTo().performClick()
            rule.onNodeWithText("Start tour").performClick()
            rule.onNodeWithContentDescription("Make it a task").performClick()
            rule.onNodeWithText("Skip").performClick()
            shows("Reminders")
        }
    }

    @Config(qualifiers = "w320dp-h520dp-night")
    @Test fun aSmallScreenCanClearTheLineAndGoBackFromTheSheetWithoutLosingEdits() {
        ActivityScenario.launch(MainActivity::class.java).use { activity ->
            startOffline()
            rule.onNodeWithText("Start tour").performClick()
            rule.onNodeWithContentDescription("Clear").performClick()
            activity.shot("compact-empty")
            rule.onNodeWithText("Use example").performClick()
            rule.onNodeWithContentDescription("Make it a task").performClick()
            rule.onNodeWithContentDescription("The new task").performTextReplacement("Studiare domani alle 14")
            activity.shot("compact-edit")
            activity.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            rule.onNodeWithContentDescription("Write a task, or find anything").assertTextContains("Studiare domani alle 14")
            rule.onNodeWithContentDescription("Make it a task").performClick()
            rule.onNodeWithContentDescription("Add task").performClick()
            rule.onNodeWithContentDescription("Done: Studiare").performClick()
            rule.onNodeWithText("Swipe right for Timeline").performClick()
            rule.onNodeWithText("Studiare").assertIsDisplayed()
            activity.shot("compact-day")
            rule.onNodeWithText("Skip").performClick()
            rule.onPool()
        }
    }

    @Test fun existingProfilesCanReplayAndNavigateWithoutSwipes() {
        app.store.firstName = "Ada"
        ActivityScenario.launch(MainActivity::class.java).use { activity ->
            rule.goFromPool("Profile and settings")
            shows("Quick tour")
            rule.onNodeWithText("Quick tour").performScrollTo().performClick()
            rule.onNodeWithText("Start tour").performClick()
            rule.onNodeWithContentDescription("Make it a task").performClick()
            rule.onNodeWithContentDescription("Add task").performClick()
            rule.onNodeWithText("Swipe right for Timeline").performClick()
            rule.onNodeWithText("Call Luca").assertIsDisplayed()
            activity.recreate()
            shows("Swipe left to return to Tasks")
            rule.onNodeWithText("Swipe left to return to Tasks").performClick()
            rule.onNodeWithText("Pull down until Focus opens").performClick()
            rule.onNodeWithContentDescription("Leave Focus").assertIsDisplayed()
            activity.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            rule.onNodeWithText("Swipe left to find Notes").performClick()
            rule.onNodeWithContentDescription("Space: All spaces").performClick()
            rule.onNode(hasTextExactly("University") and hasClickAction()).performClick()
            rule.onNodeWithText("Finish tour").performClick()
            shows("Reminders")
        }
    }
}
