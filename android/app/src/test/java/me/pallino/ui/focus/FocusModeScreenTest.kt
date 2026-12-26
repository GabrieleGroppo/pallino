package me.pallino.ui.focus

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import me.pallino.data.Task
import me.pallino.data.TaskId
import me.pallino.logic.focus.pallinoMood
import me.pallino.logic.focusContextOf
import me.pallino.logic.rankAll
import me.pallino.ui.pool.PoolSample
import me.pallino.ui.theme.PallinoTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Focus as a mode of the tasks: what can't wait and nothing else. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FocusModeScreenTest {
    @get:Rule val rule = createComposeRule()
    private val sample = PoolSample()
    private val opened = mutableListOf<TaskId>()
    private var left = 0
    private lateinit var view: View

    private fun show(tasks: List<Task>) {
        val context = focusContextOf(sample.spaces.spaces.value, sample.projects.projects.value, sample.now)
        val ranked = rankAll(tasks, context)
        val state = FocusUiState(
            isLoading = false, spaces = sample.spaces.spaces.value, ranked = ranked, todayQueue = ranked.filter { r -> r.task.day?.let { it <= sample.today } == true }, tasks = tasks,
            context = context, today = sample.today, pallino = pallinoMood(ranked.map { it.task }, sample.now, null),
        )
        rule.setContent { view = LocalView.current; PallinoTheme { FocusMode(state, {}, {}, { opened += it }) { left++ } } }
    }

    @Test fun onlyWhatCannotWaitIsThere() {
        show(sample.tasks.tasks.value)
        rule.onNodeWithText("Only what can’t wait").assertIsDisplayed()
        System.getenv("PALLINO_SHOTS")?.let { dir ->
            rule.runOnIdle {
                val image = Bitmap.createBitmap(view.rootView.width, view.rootView.height, Bitmap.Config.ARGB_8888)
                view.rootView.draw(Canvas(image))
                File(dir, "11-focus.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
        rule.onNodeWithText("Pay the electricity bill").assertIsDisplayed()
        rule.onNodeWithText("Call the plumber about the boiler").assertIsDisplayed()
        // the step still to do of what is urgent, saying of what
        rule.onNodeWithText("Check the figures").assertIsDisplayed()
        rule.onNodeWithText("Part of “Finish chapter 3”", substring = true).assertIsDisplayed()
        rule.onAllNodesWithText("Learn to make fresh pasta").assertCountEquals(0)
        rule.onAllNodesWithText("Book the hall").assertCountEquals(0)
        rule.onNodeWithText("more can wait.", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Pay the electricity bill").performClick()
        assertEquals(1, opened.size)
        rule.onNodeWithContentDescription("Leave Focus").performClick()
        assertEquals(1, left)
    }

    @Test fun withNothingUrgentTheNextOnesAre() {
        show(sample.tasks.tasks.value.filter { it.title in listOf("Dentist", "Learn to make fresh pasta") })
        rule.onNodeWithText("Nothing is urgent. Next up:").assertIsDisplayed()
        rule.onNodeWithText("Dentist").assertIsDisplayed()
    }

    @Test fun withNothingToDoItSaysSo() {
        show(emptyList())
        rule.onNodeWithText("All done. Nothing needs you right now.").assertIsDisplayed()
    }
}
