package me.pallino.ui.theme

import androidx.compose.ui.test.hasClickAction
import me.pallino.ui.pool.onPage
import me.pallino.ui.pool.onPool
import me.pallino.ui.pool.goFromPool
import me.pallino.ui.hasClickLabel
import me.pallino.ui.notePageShown
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasAnyChild
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import me.pallino.MainActivity
import me.pallino.PallinoApp
import me.pallino.data.DataEditor
import me.pallino.data.UNIVERSITY
import me.pallino.data.demoStore
import me.pallino.data.local.RoomPersistence
import me.pallino.data.settings.AppSettings
import me.pallino.data.settings.AppTheme
import me.pallino.data.store
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Profile → Theme in the real app, on the demo's data: what it changes.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h915dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ColourAndSizeScreenTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<PallinoApp>()
    private var scenario: ActivityScenario<MainActivity>? = null

    private fun withTheApp(test: (ActivityScenario<MainActivity>) -> Unit) {
        runBlocking { app.awaitOpen() }
        demoStore(RoomPersistence(app.database))
        app.store.apply {
            firstName = "Gabriele"
            lastName = "Groppo"
            selectSpaceScope(UNIVERSITY)
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            scenario = it
            test(it)
        }
    }

    private fun shows(text: String) = rule.waitUntil(10_000) { rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
    /** The theme [name] in Profile: the page scrolled down to the themes, then their row sideways to it. */
    private fun pickTheme(name: String) {
        shows(name) // Profile is up: on a slow machine it isn't yet when the menu's tap returns
        rule.onNode(hasAnyChild(hasText(name))).performScrollTo()
        rule.onNodeWithText(name).performScrollTo().performClick()
    }

    private fun saved(there: (DataEditor) -> Boolean) = until { there(app.store) }

    /** The app reads and saves off this thread, and goes on on this one: until [done]. */
    private fun until(done: () -> Boolean) {
        repeat(100) {
            rule.waitForIdle()
            if (done()) return
            Thread.sleep(100)
        }
        throw AssertionError("not done")
    }

    /** With PALLINO_SHOTS=<folder> in the environment, the screen as it is: a PNG in that folder, to look at. */
    private fun shot(name: String) {
        val dir = System.getenv("PALLINO_SHOTS")?.let(::File) ?: return
        rule.waitForIdle()
        dir.mkdirs()
        scenario?.onActivity { a ->
            val view = a.window.decorView
            val image = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(image))
            File(dir, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    /** As Profile does it: the screens hear of it. */
    private fun choose(change: (AppSettings) -> AppSettings) = runBlocking { app.container.settings.updateSettings(change) }

    @Test fun profileChoosesDraculaAtTheEndOfTheThemesRow() = withTheApp {
        rule.goFromPool("Profile and settings")
        // the last of the row, reached by scrolling it sideways
        pickTheme("Dracula")
        saved { it.appTheme == AppTheme.Dracula }
        until { DisplayFamily == CodeFamily } // its titles in JetBrains Mono
    }

    @Test fun profileHasNoChoiceOfColourOrSizeAndNoFireworks() = withTheApp {
        rule.goFromPool("Profile and settings")
        shows("Typewriter")
        listOf("Fireworks", "Extra high", "Size").forEach { rule.onAllNodesWithText(it, substring = true).assertCountEquals(0) }
        pickTheme("Typewriter")
        saved { it.appTheme == AppTheme.Typewriter }
        // for a version before themes took the colour
        assertEquals("low", app.store.settingsSnapshot()["colour"])
        assertEquals("true", app.store.settingsSnapshot()["lowColour"])
        shot("profile_choices")
        pickTheme("Pallino")
        saved { it.appTheme == AppTheme.Pallino }
    }

    @Test fun aProjectIsAHashtagInTheTasks() = withTheApp {
        rule.onPool()
        rule.onNodeWithContentDescription("By project").performClick()
        until { rule.onAllNodes(hasText("#Exams") and isHeading()).fetchSemanticsNodes().size == 1 }
        rule.onNode(hasText("#Exams") and isHeading()).performClick()
        rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("Only #Exams, ", substring = true).fetchSemanticsNodes().isNotEmpty() }
        shot("4_project")
    }

    /** The colour of the screen at [xDp], [yDp] from its top left. */
    private fun pixel(xDp: Float, yDp: Float): Int {
        rule.waitForIdle()
        var colour = 0
        scenario?.onActivity { a ->
            val view = a.window.decorView
            val image = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(image))
            val density = a.resources.displayMetrics.density
            val x = (if (xDp < 0) view.width + xDp * density else xDp * density).toInt()
            colour = image.getPixel(x, (yDp * density).toInt())
        }
        return colour
    }

    /** Where the pool is a page has its name at the top, on the theme's own surface, and no path. */
    @Test fun thePagesNameIsOnTheThemesSurface() = withTheApp {
        rule.onPool()
        rule.onNodeWithContentDescription("Profile").performClick()
        shows("Spaces and people")
        rule.onNodeWithText("Spaces and people").performClick()
        until { rule.onAllNodes(hasText("Spaces") and isHeading()).fetchSemanticsNodes().size == 1 }
        for (theme in listOf(AppTheme.Dracula, AppTheme.Pallino)) {
            choose { it.copy(appTheme = theme) }
            until { Appearance.appTheme == theme }
            rule.onNode(hasText("Spaces") and isHeading()).assertExists()
            assertEquals(Integer.toHexString(Ink.Surface.toArgb()), Integer.toHexString(pixel(3f, 4f)))
            shot("path_${theme.name.lowercase()}")
        }
        rule.onAllNodes(hasClickLabel("Go to folder")).assertCountEquals(0)
    }

    @Test fun tasksNotesAndANote() = withTheApp { scenario ->
        rule.onPool()
        shot("1_tasks")
        rule.goFromPool("Notes")
        shows("Federated learning")
        shot("2_notes")
        rule.onAllNodes(hasText("Federated learning", substring = true) and hasClickAction()).onFirst().performClick()
        rule.waitUntil(10_000) { rule.notePageShown() }
        shot("3_note")
        scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        rule.onPage("Notes")
    }
}
