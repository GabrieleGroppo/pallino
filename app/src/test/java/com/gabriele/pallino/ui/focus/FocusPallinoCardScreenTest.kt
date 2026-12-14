package com.gabriele.pallino.ui.focus

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.TestData
import com.gabriele.pallino.data.inDays
import com.gabriele.pallino.data.sid
import com.gabriele.pallino.data.tid
import com.gabriele.pallino.ui.FocusScreen
import com.gabriele.pallino.ui.Toaster
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Pallino and Review today, one card at the top of Focus. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FocusPallinoCardScreenTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun week(): TestData = TestData().apply {
        store.addTask(Task(tid(0), sid(0), "Write the report", day = inDays(0), prio = 1))
        store.addTask(Task(tid(0), sid(0), "Call the bank", day = inDays(0), prio = 2))
        store.addTask(Task(tid(0), sid(0), "Water the plants", day = inDays(0), prio = 3))
        store.addTask(Task(tid(0), sid(0), "Send the slides", deadline = inDays(1), prio = 2))
        store.addTask(Task(tid(0), sid(0), "Book the dentist", day = inDays(3)))
    }

    @Test fun underPallinoReviewTodaySaysHowManyAndStartsTheReview() {
        rule.setContent { FocusScreen(week(), Toaster(), onNav = {}) }
        rule.onNodeWithText("A deadline is close").assertExists()
        rule.onAllNodesWithText("Send the slides", substring = true).assertCountEquals(1) // in the list only, not on the card
        shot("focus")
        // Pallino and Review today stay as the ranking scrolls
        // on a task well inside the list: the last one is at its bottom edge, by the bar
        rule.onNodeWithText("Call the bank").performTouchInput { swipeUp() }
        rule.onNodeWithText("A deadline is close").assertIsDisplayed()
        rule.onNodeWithText("Ranked by importance", substring = true).assertDoesNotExist()
        shot("focus-scrolled")
        rule.onNodeWithText("Review today").assertIsDisplayed().performClick()
        rule.onNodeWithText("1 of 3").assertExists()
    }

    @Test fun focusShowsTheProjectAndReviewsOnlyItsTasks() {
        val data = week()
        val project = data.store.addProject(sid(0), "Conference")
        data.store.addTask(Task(tid(0), sid(0), "Reserve hall", day = inDays(0), projectId = project.id))
        data.store.showInOverviews(sid(0), project.id.value)
        rule.setContent { FocusScreen(data, Toaster(), onNav = {}) }
        rule.onNodeWithText("Conference").assertIsDisplayed()
        rule.onNodeWithText("Reserve hall").assertIsDisplayed()
        rule.onNodeWithText("Call the bank").assertDoesNotExist()
        shot("focus-project")
        rule.onNodeWithText("Review today").performClick()
        rule.onNodeWithText("1 of 1").assertExists()
    }

    @Test fun withNothingForTodayThereIsNoReviewButton() {
        val data = TestData().apply { store.addTask(Task(tid(0), sid(0), "Book the dentist", day = inDays(3))) }
        rule.setContent { FocusScreen(data, Toaster(), onNav = {}) }
        rule.onNodeWithText("All calm").assertExists()
        rule.onAllNodesWithText("Review today").assertCountEquals(0)
        shot("focus-nothing-today")
    }

    /** With PALLINO_SHOTS=<folder> in the environment, the screen as it is: a PNG in that folder, to look at. */
    private fun shot(name: String) {
        val dir = System.getenv("PALLINO_SHOTS")?.let(::File) ?: return
        rule.waitForIdle()
        dir.mkdirs()
        val view = rule.activity.window.decorView
        val image = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { view.draw(Canvas(image)) }
        File(dir, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
