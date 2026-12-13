package com.gabriele.pallino.ui.theme

import com.gabriele.pallino.ui.notePageShown
import com.gabriele.pallino.data.TASKS_FIRST
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.hasText
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.gabriele.pallino.MainActivity
import com.gabriele.pallino.PallinoApp
import com.gabriele.pallino.data.DataEditor
import com.gabriele.pallino.data.UNIVERSITY
import com.gabriele.pallino.data.demoStore
import com.gabriele.pallino.data.local.RoomPersistence
import com.gabriele.pallino.data.settings.AppSettings
import com.gabriele.pallino.data.settings.ColourMode
import com.gabriele.pallino.data.settings.NotesLayout
import com.gabriele.pallino.data.settings.UiSize
import com.gabriele.pallino.data.store
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Profile → Colour and Size in the real app, on the demo's data: what they change on Tasks, Notes and a note; and
 * Notes as a list (⋯ → Show as list).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h915dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ColourAndSizeScreenTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<PallinoApp>()
    private var scenario: ActivityScenario<MainActivity>? = null

    @After
    fun backToDefaults() {
        Appearance.colour = ColourMode.Default
        Appearance.size = UiSize.Standard
    }

    private fun withTheApp(test: (ActivityScenario<MainActivity>) -> Unit) {
        runBlocking { app.awaitOpen() }
        demoStore(RoomPersistence(app.database))
        app.store.apply {
            navigation = TASKS_FIRST
            firstName = "Gabriele"
            lastName = "Groppo"
            selectSpaceScope(UNIVERSITY)
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            scenario = it
            test(it)
        }
    }

    /** [text] as a whole text, as the title of all spaces, not a part of the menu's "All spaces, 14 open". */
    private fun showsTitle(text: String) = rule.waitUntil(10_000) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    private fun shows(text: String) = rule.waitUntil(10_000) { rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
    /** A note's card, by its name (what TalkBack calls it: it isn't shown over the text). */
    private fun described(name: String) = rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription(name).fetchSemanticsNodes().isNotEmpty() }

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

    /** Where the line under the big title of Tasks starts, in dp from the top of the screen. */
    private fun summaryTop(): Float {
        val node = rule.onAllNodesWithText("7 open", substring = true).fetchSemanticsNodes().first()
        val density = app.resources.displayMetrics.density
        return node.boundsInRoot.top / density
    }

    @Test fun profileChoosesLowHighOrExtraHighColourAndTheSize() = withTheApp {
        shows("7 open")
        assertEquals(ColourMode.Low, app.store.colour)
        rule.onNodeWithContentDescription("Menu: spaces and projects").performClick()
        rule.onNodeWithText("Profile & settings").performClick()
        shows("Extra high")
        rule.onNodeWithText("Extra high").performScrollTo().performClick()
        saved { it.colour == ColourMode.Extra }
        assertEquals("false", app.store.settingsSnapshot()["lowColour"]) // high colour, for a version before the choice
        rule.onNodeWithText("High").performScrollTo().performClick()
        saved { it.colour == ColourMode.High }
        rule.onNodeWithText("Small").performScrollTo().performClick()
        saved { it.size == UiSize.Small }
        shot("profile_choices")
        rule.onNodeWithText("Low").performScrollTo().performClick()
        saved { it.colour == ColourMode.Low }
        assertEquals("true", app.store.settingsSnapshot()["lowColour"])
    }

    @Test fun smallTakesTheTitleUpForMoreOfTheList() = withTheApp {
        shows("7 open")
        val standard = summaryTop()
        choose { it.copy(size = UiSize.Small) }
        until { Appearance.compact }
        val small = summaryTop()
        // no big title: where the page is goes in the bar, beside ☰
        assertTrue("standard $standard, small $small", small < standard - 40f)
    }

    @Test fun smallSaysTheSpaceAndTheProjectInTheBar() = withTheApp {
        shows("7 open")
        choose { it.copy(size = UiSize.Small, colour = ColourMode.High) }
        until { Appearance.compact }
        rule.onNode(hasText("University") and hasText("7 open", substring = true)).assertExists()
        rule.onNodeWithContentDescription("Menu: spaces and projects").performClick()
        rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("Exams, ", substring = true).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithContentDescription("Exams, ", substring = true).performClick()
        until { rule.onAllNodes(hasText("University") and hasText("Exams", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        shot("high_small_4_project")
        rule.onNodeWithText("Notes").performClick()
        described("Algorithms – midterm topics")
        rule.onNode(hasText("University") and hasText("Exams", substring = true)).assertExists()
        shot("high_small_5_notes_project")
    }

    @Test fun notesShowAsAListFromTheMoreMenuAndBackAsCards() = withTheApp {
        shows("7 open")
        rule.onNodeWithText("Notes").performClick()
        described("Thesis ideas")
        rule.onNodeWithContentDescription("More: import, templates, archive").performClick()
        rule.onNodeWithText("Show as list").performClick()
        saved { it.notesLayout == NotesLayout.List }
        rule.waitForIdle()
        shot("notes_list_low")
        // a row is as wide as the page: the two notes are one above the other, not side by side
        val density = app.resources.displayMetrics.density
        val thesis = rule.onNodeWithContentDescription("Thesis ideas").fetchSemanticsNode().boundsInRoot
        val algo = rule.onNodeWithContentDescription("Algorithms – midterm topics").fetchSemanticsNode().boundsInRoot
        assertTrue("thesis $thesis, algorithms $algo", algo.top > thesis.bottom && (algo.left - thesis.left) / density < 4f)
        choose { it.copy(colour = ColourMode.High) }
        until { Appearance.colour == ColourMode.High }
        shot("notes_list_high")
        rule.onNodeWithContentDescription("Thesis ideas").performClick()
        rule.waitUntil(10_000) { rule.notePageShown() }
        assertEquals(NotesLayout.List, app.store.notesLayout) // a note opened from the list leaves it a list
        rule.onNodeWithContentDescription("Back").performClick()
        described("Thesis ideas")
        rule.onNodeWithContentDescription("More: import, templates, archive").performClick()
        rule.onNodeWithText("Show as grid").performClick()
        saved { it.notesLayout == NotesLayout.Grid }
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

    @Test fun allSpacesInHighColourHasTheSpacesColoursBehindTheHeader() = withTheApp {
        shows("7 open")
        choose { it.copy(colour = ColourMode.High) }
        until { Appearance.colour == ColourMode.High }
        rule.onNodeWithContentDescription("Menu: spaces and projects").performClick()
        rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("All spaces, ", substring = true).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithContentDescription("All spaces, ", substring = true).performClick()
        showsTitle("All spaces")
        shot("high_all_spaces_tasks")
        // a gradient through the spaces' colours from side to side, not the charcoal
        val left = pixel(3f, 4f)
        val right = pixel(-3f, 4f)
        val charcoal = Ink.Neutral.toArgb()
        assertTrue("left ${Integer.toHexString(left)}, right ${Integer.toHexString(right)}", left != right && left != charcoal && right != charcoal)
        // in low colour it is grey, as before
        choose { it.copy(colour = ColourMode.Low) }
        until { Appearance.lowColour }
        assertEquals(pixel(3f, 4f), pixel(-3f, 4f))
    }

    @Test fun theSideMenuIsOnTheGreyInHighColourAndOnTheColourShownInExtraHigh() = withTheApp {
        shows("7 open")
        val university = app.store.spaces.first { it.id == UNIVERSITY }
        for (colour in listOf(ColourMode.High, ColourMode.Extra)) {
            choose { it.copy(colour = colour) }
            until { Appearance.colour == colour }
            rule.onNodeWithContentDescription("Menu: spaces and projects").performClick()
            rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("All spaces, ", substring = true).fetchSemanticsNodes().isNotEmpty() }
            rule.mainClock.advanceTimeBy(1_000) // the drawer all the way in
            shot("menu_${colour.key}")
            if (colour == ColourMode.High) {
                assertEquals(Integer.toHexString(Ink.Backdrop.toArgb()), Integer.toHexString(pixel(200f, 6f)))
            } else {
                // University's colour while it is shown…
                assertEquals(Integer.toHexString(university.main.toArgb()), Integer.toHexString(pixel(200f, 6f)))
                // …all the spaces' colours, from side to side, with All spaces
                rule.onNodeWithContentDescription("All spaces, ", substring = true).performClick()
                showsTitle("All spaces")
                rule.onNodeWithContentDescription("Menu: spaces and projects").performClick()
                rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("All spaces, ", substring = true).fetchSemanticsNodes().isNotEmpty() }
                rule.mainClock.advanceTimeBy(1_000)
                shot("menu_extra_all")
                val left = pixel(8f, 6f)
                val right = pixel(300f, 6f)
                assertTrue("left ${Integer.toHexString(left)}, right ${Integer.toHexString(right)}", left != right)
            }
            rule.onNodeWithContentDescription("Close the menu").performClick()
            rule.waitForIdle()
        }
    }

    @Test fun eachColourAndSizeOnTasksNotesAndANote() = withTheApp { scenario ->
        shows("7 open")
        for (size in UiSize.entries) for (colour in ColourMode.entries) {
            choose { it.copy(colour = colour, size = size) }
            until { Appearance.colour == colour && Appearance.size == size }
            val name = "${colour.key}_${size.key}"
            rule.onNodeWithText("Tasks").performClick()
            shows("7 open")
            shot("${name}_1_tasks")
            rule.onNodeWithText("Notes").performClick()
            described("Thesis ideas")
            shot("${name}_2_notes")
            rule.onNodeWithContentDescription("Thesis ideas").performClick()
            rule.waitUntil(10_000) { rule.notePageShown() }
            shot("${name}_3_note")
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            described("Thesis ideas")
        }
    }
}
