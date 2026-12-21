package me.pallino.ui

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
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import me.pallino.MainActivity
import me.pallino.PallinoApp
import me.pallino.data.NavDestination
import me.pallino.data.NavigationPreferences
import me.pallino.data.notes.NoteHeader
import me.pallino.data.notes.NoteRepository
import me.pallino.data.store
import me.pallino.ui.notes.NotesMode
import me.pallino.ui.notes.NotesViewModel
import me.pallino.ui.theme.PallinoTheme
import kotlinx.coroutines.Dispatchers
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

/** The app, opened after it was closed, starts on the first tab of the bar, from the left; Back ends there. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h915dp")
class FirstTabScreenTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<PallinoApp>()

    /** The tab [label] of the bar. */
    private fun tab(label: String): SemanticsMatcher = hasText(label) and isSelectable()

    /** Until the tab [label] is the one shown. */
    private fun shown(label: String) =
        rule.waitUntil(10_000) { rule.onAllNodes(tab(label) and isSelected()).fetchSemanticsNodes().isNotEmpty() }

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
        app.store.navigation = NavigationPreferences(listOf(NavDestination.Notes, NavDestination.Tasks))
        val c = app.container
        val headers = MutableSharedFlow<List<NoteHeader>>(replay = 1)
        val notes = object : NoteRepository by c.notes {
            override fun observeNoteHeaders() = headers
        }
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.viewModelStore.put("notes", NotesViewModel(
                    NotesMode.Notes, notes, c.spaces, c.projects, c.settings, c.trash, c.messages,
                    c.appScope, SavedStateHandle(), Dispatchers.Default,
                ))
                activity.setContent { PallinoTheme { Pallino(open = Open.App) } }
            }
            rule.waitUntil(10_000) {
                rule.waitForIdle()
                headers.subscriptionCount.value > 0
            }
            rule.onNodeWithContentDescription("Loading Pallino").assertIsDisplayed()
            rule.onNodeWithText("All spaces").assertDoesNotExist()
            System.getenv("PALLINO_SHOTS")?.let { dir ->
                File(dir).mkdirs()
                scenario.onActivity { activity ->
                    val view = activity.window.decorView
                    val image = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
                    view.draw(Canvas(image))
                    File(dir, "launch.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
                }
            }
            assertTrue(headers.tryEmit(emptyList()))
            shown("Notes")
            rule.onNodeWithContentDescription("Loading Pallino").assertDoesNotExist()
            rule.onNodeWithContentDescription("Filters").assertIsDisplayed()
        }
    }

    @Test fun itOpensOnHomeTheFirstTabUnlessTheTabsWereMoved() {
        app.store.firstName = "Ada"
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            shown("Home")
            // another tab: Back goes to the first, and from there leaves the app
            rule.onNode(tab("Tasks")).performClick()
            shown("Tasks")
            assertFalse(back(scenario))
            shown("Home")
            assertTrue(back(scenario))
        }
    }

    @Test fun withNotesMovedFirstItOpensOnNotesAndBackEndsThere() {
        app.store.firstName = "Ada"
        app.store.navigation = NavigationPreferences(
            listOf(NavDestination.Notes, NavDestination.Focus, NavDestination.Timeline, NavDestination.Tasks),
        )
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            shown("Notes")
            rule.onNode(tab("Tasks")).performClick()
            shown("Tasks")
            assertFalse(back(scenario))
            shown("Notes")
            assertTrue(back(scenario))
        }
    }

    /** Search first in the bar is a page over another: the app opens on the one after it. */
    @Test fun aSearchPinnedFirstIsNotWhereItOpens() {
        app.store.firstName = "Ada"
        app.store.navigation = NavigationPreferences(listOf(NavDestination.Search, NavDestination.Timeline, NavDestination.Tasks))
        ActivityScenario.launch(MainActivity::class.java).use {
            shown("Timeline")
        }
    }

    /** A pull down brings the path to the thumb, with the keyboard waiting; its magnifier is the way to Search. */
    @Test fun aPullDownOpensThePathAndSearchIsFromThere() {
        app.store.firstName = "Ada"
        ActivityScenario.launch(MainActivity::class.java).use {
            shown("Home")
            fun there(what: String) = rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription(what).fetchSemanticsNodes().isNotEmpty() }
            rule.onAllNodesWithContentDescription("Folder path").assertCountEquals(0)
            rule.onNodeWithText("Nothing due today.").performTouchInput { swipeDown(startY = center.y, endY = center.y + 900f, durationMillis = 400) }
            there("Folder path")
            rule.onNodeWithContentDescription("Folder path").assertIsNotFocused()
            rule.onNodeWithContentDescription("Search instead").performClick()
            there("Search notes and tasks")
            rule.onAllNodesWithContentDescription("Folder path").assertCountEquals(0)
        }
    }
}
