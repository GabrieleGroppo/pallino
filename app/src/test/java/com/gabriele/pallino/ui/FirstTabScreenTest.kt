package com.gabriele.pallino.ui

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
import com.gabriele.pallino.MainActivity
import com.gabriele.pallino.PallinoApp
import com.gabriele.pallino.data.NavDestination
import com.gabriele.pallino.data.NavigationPreferences
import com.gabriele.pallino.data.notes.NoteHeader
import com.gabriele.pallino.data.notes.NoteRepository
import com.gabriele.pallino.data.store
import com.gabriele.pallino.ui.notes.NotesMode
import com.gabriele.pallino.ui.notes.NotesViewModel
import com.gabriele.pallino.ui.theme.PallinoTheme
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
        app.store.navigation = NavigationPreferences(listOf(NavDestination.Notes))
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
            rule.onNodeWithContentDescription("Menu: spaces and projects").assertDoesNotExist()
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
            rule.onNodeWithText("Bookmarks").assertIsDisplayed()
        }
    }

    @Test fun itOpensOnFocusTheFirstTabUnlessTheTabsWereMoved() {
        app.store.firstName = "Ada"
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            shown("Focus")
            // another tab: Back goes to the first, and from there leaves the app
            rule.onNode(tab("Tasks")).performClick()
            shown("Tasks")
            assertFalse(back(scenario))
            shown("Focus")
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

    /** Focus hidden: the first tab shown is the one it opens on. */
    @Test fun aHiddenFirstTabIsSkipped() {
        app.store.firstName = "Ada"
        app.store.navigation = NavigationPreferences(hidden = setOf(NavDestination.Focus))
        ActivityScenario.launch(MainActivity::class.java).use {
            shown("Timeline")
        }
    }
}
