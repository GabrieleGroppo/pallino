package me.pallino.ui

import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isSelected
import me.pallino.ui.tasks.TaskCommands
import me.pallino.ui.pool.onPoolLine
import me.pallino.ui.pool.onPool
import me.pallino.ui.pool.goFromPool
import me.pallino.ui.pool.PoolViewModel
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertCountEquals
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.SavedStateHandle
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import me.pallino.MainActivity
import me.pallino.PallinoApp
import me.pallino.data.NavDestination
import me.pallino.data.NavigationPreferences
import me.pallino.data.Task
import me.pallino.data.tasks.TaskRepository
import me.pallino.data.store
import me.pallino.ui.theme.PallinoTheme
import kotlinx.coroutines.flow.MutableSharedFlow
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The app, opened after it was closed, starts on the pool, whatever the bar was before; Back ends there. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h915dp")
class FirstTabScreenTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<PallinoApp>()

    /** Back, as the gesture or the button gives it; true if it left the app. */
    private fun back(scenario: ActivityScenario<MainActivity>): Boolean {
        var left = false
        scenario.onActivity {
            it.onBackPressedDispatcher.onBackPressed()
            left = it.isFinishing
        }
        return left
    }

    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun theMascotStaysUntilTheFirstPageHasItsDataEvenWhenTheListIsEmpty() {
        app.store.firstName = "Ada"
        val c = app.container
        val held = MutableSharedFlow<List<Task>>(replay = 1)
        val tasks = object : TaskRepository by c.tasks {
            override fun observeTasks() = held
        }
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                // in place of the one the app would make
                activity.viewModelStore.put("androidx.lifecycle.ViewModelProvider.DefaultKey:" + PoolViewModel::class.java.name, PoolViewModel(
                    tasks, c.notes, c.spaces, c.projects, c.settings, c.today, c.trash, c.messages,
                    TaskCommands(c.tasks, c.messages), c.celebrations, c.appScope, SavedStateHandle(),
                ))
                activity.setContent { PallinoTheme { Pallino(open = Open.App) } }
            }
            rule.waitUntil(10_000) {
                rule.waitForIdle()
                held.subscriptionCount.value > 0
            }
            rule.onNodeWithContentDescription("Loading Pallino").assertIsDisplayed()
            rule.onNodeWithContentDescription("Profile and more").assertDoesNotExist()
            System.getenv("PALLINO_SHOTS")?.let { dir ->
                File(dir).mkdirs()
                scenario.onActivity { activity ->
                    val view = activity.window.decorView
                    val image = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
                    view.draw(Canvas(image))
                    File(dir, "launch.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
                }
            }
            assertTrue(held.tryEmit(emptyList()))
            rule.onPool()
            rule.onNodeWithContentDescription("Loading Pallino").assertDoesNotExist()
            rule.onNodeWithText("Nothing to do yet").assertIsDisplayed()
        }
    }

    @Test fun itOpensOnThePoolAndBackEndsThere() {
        app.store.firstName = "Ada"
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            // another page: Back goes to the page it was opened from, beside the tasks, then to them, and from there leaves the app
            rule.goFromPool("Timeline")
            rule.waitUntil(10_000) { rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isEmpty() }
            rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("Back to the tasks").fetchSemanticsNodes().isEmpty() }
            assertFalse(back(scenario))
            rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("Back to the tasks").fetchSemanticsNodes().isNotEmpty() }
            assertFalse(back(scenario))
            rule.onPool()
            rule.waitForIdle()
            assertTrue(back(scenario))
        }
    }

    /** What is written is the first thing Back takes away, then the filter, then the app. */
    @Test fun backTakesAwayTheWordsThenTheFilterThenTheApp() {
        app.store.firstName = "Ada"
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            rule.onPool()
            rule.onNodeWithContentDescription("Write a task, or find one").performTextInput("Buy milk #groceries")
            rule.waitUntil(10_000) { rule.onAllNodesWithText("#groceries (new)", substring = true, ignoreCase = true).fetchSemanticsNodes().isNotEmpty() }
            rule.onNodeWithContentDescription("Add task").performClick()
            rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("#groceries, 1 to do", ignoreCase = true).fetchSemanticsNodes().isNotEmpty() }
            rule.onNodeWithContentDescription("#groceries, 1 to do", ignoreCase = true).performClick()
            fun filtered() = rule.onAllNodes(isSelected()).fetchSemanticsNodes().isNotEmpty()
            rule.waitUntil(10_000) { filtered() }
            rule.onNodeWithContentDescription("Write a task, or find one").performTextInput("eggs")
            rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("Clear").fetchSemanticsNodes().isNotEmpty() }
            assertFalse(back(scenario))
            rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("Clear").fetchSemanticsNodes().isEmpty() }
            assertTrue(filtered())
            assertFalse(back(scenario))
            rule.waitUntil(10_000) { !filtered() }
            assertTrue(back(scenario))
        }
    }

    /** The bar arranged before the pool was there doesn't choose where the app opens any more. */
    @Test fun theTabsMovedBeforeDoNotMoveIt() {
        app.store.firstName = "Ada"
        app.store.navigation = NavigationPreferences(listOf(NavDestination.Notes, NavDestination.Focus, NavDestination.Timeline, NavDestination.Tasks))
        ActivityScenario.launch(MainActivity::class.java).use { rule.onPool() }
    }

    /** A pull down brings the path to the thumb, with the keyboard waiting; Search, one of its places, is the pool's line. */
    @Test fun aPullDownOpensThePathAndSearchIsFromThere() {
        app.store.firstName = "Ada"
        ActivityScenario.launch(MainActivity::class.java).use {
            rule.goFromPool("Notes")
            fun there(what: String) = rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription(what).fetchSemanticsNodes().isNotEmpty() }
            there("Add")
            rule.onAllNodesWithContentDescription("Folder path").assertCountEquals(0)
            rule.onNode(isRoot()).performTouchInput { swipeDown(startY = height * 0.45f, endY = height * 0.45f + 900f, durationMillis = 400) }
            there("Folder path")
            rule.onNodeWithContentDescription("Folder path").assertIsNotFocused()
            rule.onNodeWithContentDescription("~/search/").performClick()
            rule.onPoolLine()
            rule.onAllNodesWithContentDescription("Folder path").assertCountEquals(0)
        }
    }
}
