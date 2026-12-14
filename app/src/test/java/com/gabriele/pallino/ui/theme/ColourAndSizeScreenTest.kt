package com.gabriele.pallino.ui.theme

import com.gabriele.pallino.ui.notePageShown
import com.gabriele.pallino.data.TASKS_FIRST
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyChild
import androidx.compose.ui.test.hasText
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
import com.gabriele.pallino.MainActivity
import com.gabriele.pallino.PallinoApp
import com.gabriele.pallino.data.DataEditor
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.UNIVERSITY
import com.gabriele.pallino.data.demoStore
import com.gabriele.pallino.data.local.RoomPersistence
import com.gabriele.pallino.data.settings.AppSettings
import com.gabriele.pallino.data.settings.AppTheme
import com.gabriele.pallino.data.settings.ColourMode
import com.gabriele.pallino.data.settings.NotesLayout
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
    /** The theme [name] in Profile: the page scrolled down to the themes, then their row sideways to it. */
    private fun pickTheme(name: String) {
        rule.onNode(hasAnyChild(hasText(name))).performScrollTo()
        rule.onNodeWithText(name).performScrollTo().performClick()
    }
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

    /** Tasks of University is up: one of its tasks, without a project, is shown. */
    private fun onTasks() = shows("Prepare slides for the reading group")

    @Test fun profileChoosesDraculaAtTheEndOfTheThemesRow() = withTheApp {
        onTasks()
        rule.onNodeWithContentDescription("Menu: spaces and projects").performClick()
        rule.onNodeWithText("Profile & settings").performClick()
        // the last of the row, reached by scrolling it sideways
        pickTheme("Dracula")
        saved { it.appTheme == AppTheme.Dracula && it.colour == ColourMode.Low }
        until { DisplayFamily == CodeFamily } // its titles in JetBrains Mono
    }

    @Test fun profileChoosesFireworksForAllTheColours() = withTheApp {
        onTasks()
        assertEquals(ColourMode.Low, app.store.colour)
        rule.onNodeWithContentDescription("Menu: spaces and projects").performClick()
        rule.onNodeWithText("Profile & settings").performClick()
        shows("Fireworks")
        // no choice of colour of its own any more: the theme is it
        rule.onAllNodesWithText("Extra high").assertCountEquals(0)
        pickTheme("Fireworks")
        saved { it.appTheme == AppTheme.Fireworks && it.colour == ColourMode.Extra }
        assertEquals("extra", app.store.settingsSnapshot()["colour"]) // for a version before themes took the colour
        // one size only: no choice of it
        rule.onAllNodesWithText("Size").assertCountEquals(0)
        shot("profile_choices")
        pickTheme("Pallino")
        saved { it.colour == ColourMode.Low }
        assertEquals("true", app.store.settingsSnapshot()["lowColour"])
    }

    @Test fun theBarSaysTheSpaceAndTheProjectWithNoBigTitle() = withTheApp {
        onTasks()
        choose { it.copy(appTheme = AppTheme.Fireworks) }
        until { Appearance.colour == ColourMode.Extra }
        // the space beside ☰ is the title: no big one under it, the page is said by the navigation bar only
        rule.onAllNodesWithText("University").onFirst().assertExists()
        rule.onAllNodesWithText("Tasks").assertCountEquals(1)
        rule.onNodeWithContentDescription("Menu: spaces and projects").performClick()
        rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("Exams, ", substring = true).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithContentDescription("Exams, ", substring = true).performClick()
        until { rule.onAllNodes(hasText("University") and hasText("Exams", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        shot("high_4_project")
        rule.onNodeWithText("Notes").performClick()
        described("Algorithms – midterm topics")
        rule.onNode(hasText("University") and hasText("Exams", substring = true)).assertExists()
        shot("high_5_notes_project")
    }

    @Test fun notesShowAsAListUnlessCardsAreChosenFromTheMoreMenu() = withTheApp {
        onTasks()
        app.store.addNote(Note(NoteId(""), UNIVERSITY, "Library", "Return the library books\n\n#reading", pinned = true))
        app.store.addNote(Note(NoteId(""), UNIVERSITY, "Lab", "Meet the research group in the lab to plan next month's experiments and order supplies.\n\n#research"))
        rule.onNodeWithText("Notes").performClick()
        described("Thesis ideas")
        described("Lab")
        assertEquals(NotesLayout.List, app.store.notesLayout) // the default
        rule.waitForIdle()
        shot("notes_list_low")
        val notes = rule.onAllNodesWithText("Notes").onFirst()
        val bookmarks = rule.onNodeWithText("Bookmarks")
        notes.assertIsSelected()
        bookmarks.performClick()
        until { rule.onAllNodesWithContentDescription("Thesis ideas").fetchSemanticsNodes().isEmpty() }
        bookmarks.assertIsSelected()
        shot("bookmarks_low")
        notes.performClick()
        described("Thesis ideas")
        // The two chips start at the cards' edge. The gap stays the same after the last pin.
        val density = app.resources.displayMetrics.density
        val library = rule.onNodeWithContentDescription("Library").fetchSemanticsNode().boundsInRoot
        val thesis = rule.onNodeWithContentDescription("Thesis ideas").fetchSemanticsNode().boundsInRoot
        val lab = rule.onNodeWithContentDescription("Lab").fetchSemanticsNode().boundsInRoot
        val algo = rule.onNodeWithContentDescription("Algorithms – midterm topics").fetchSemanticsNode().boundsInRoot
        val notesChip = notes.fetchSemanticsNode().boundsInRoot
        val bookmarksChip = bookmarks.fetchSemanticsNode().boundsInRoot
        assertEquals(thesis.left, notesChip.left, 1f)
        assertEquals(8f, (bookmarksChip.left - notesChip.right) / density, 1f)
        assertTrue(bookmarksChip.right < thesis.right)
        assertTrue(library.height < thesis.height)
        assertEquals(8f, (thesis.top - library.bottom) / density, 1f)
        assertEquals(8f, (lab.top - thesis.bottom) / density, 1f)
        assertEquals(8f, (algo.top - lab.bottom) / density, 1f)
        rule.onAllNodesWithText("Today").assertCountEquals(2)
        rule.onAllNodesWithText("Pinned").assertCountEquals(0)
        rule.onAllNodesWithText("Others").assertCountEquals(0)
        choose { it.copy(appTheme = AppTheme.Fireworks) }
        until { Appearance.colour == ColourMode.Extra }
        shot("notes_list_fireworks")
        rule.onNodeWithContentDescription("Thesis ideas").performClick()
        rule.waitUntil(10_000) { rule.notePageShown() }
        assertEquals(NotesLayout.List, app.store.notesLayout) // a note opened from the list leaves it a list
        rule.onNodeWithContentDescription("Back").performClick()
        described("Thesis ideas")
        rule.onNodeWithContentDescription("More: import, templates, archive").performClick()
        rule.onNodeWithText("Show as grid").performClick()
        saved { it.notesLayout == NotesLayout.Grid }
        rule.onAllNodesWithText("Today").assertCountEquals(2)
        rule.onAllNodesWithText("Pinned").assertCountEquals(0)
        rule.onAllNodesWithText("Others").assertCountEquals(0)
        val left = rule.onNodeWithContentDescription("Library").fetchSemanticsNode().boundsInRoot
        val right = rule.onNodeWithContentDescription("Thesis ideas").fetchSemanticsNode().boundsInRoot
        val next = rule.onNodeWithContentDescription("Lab").fetchSemanticsNode().boundsInRoot
        assertEquals(10f, (right.left - left.right) / density, 1f)
        assertEquals(left.top, right.top, 1f)
        assertEquals(10f, (next.top - minOf(left.bottom, right.bottom)) / density, 1f)
        shot("notes_grid")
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

    @Test fun allSpacesInFireworksHasTheSpacesColoursBehindTheHeader() = withTheApp {
        onTasks()
        choose { it.copy(appTheme = AppTheme.Fireworks) }
        until { Appearance.colour == ColourMode.Extra }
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
        choose { it.copy(appTheme = AppTheme.Pallino) }
        until { Appearance.lowColour }
        assertEquals(pixel(3f, 4f), pixel(-3f, 4f))
    }

    @Test fun theSideMenuInFireworksIsOnTheColourShown() = withTheApp {
        onTasks()
        val university = app.store.spaces.first { it.id == UNIVERSITY }
        run {
            choose { it.copy(appTheme = AppTheme.Fireworks) }
            until { Appearance.colour == ColourMode.Extra }
            rule.onNodeWithContentDescription("Menu: spaces and projects").performClick()
            rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("All spaces, ", substring = true).fetchSemanticsNodes().isNotEmpty() }
            rule.mainClock.advanceTimeBy(1_000) // the drawer all the way in
            shot("menu_extra")
            run {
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

    @Test fun eachColourOnTasksNotesAndANote() = withTheApp { scenario ->
        onTasks()
        for (colour in ColourMode.entries) {
            choose { it.copy(appTheme = if (colour == ColourMode.Extra) AppTheme.Fireworks else AppTheme.Pallino) }
            until { Appearance.colour == colour }
            val name = colour.key
            onTasks()
            shot("${name}_1_tasks")
            rule.onNodeWithText("Notes").performClick()
            described("Thesis ideas")
            shot("${name}_2_notes")
            rule.onNodeWithContentDescription("Thesis ideas").performClick()
            rule.waitUntil(10_000) { rule.notePageShown() }
            shot("${name}_3_note")
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            described("Thesis ideas")
            rule.onNodeWithText("Tasks").performClick() // from Notes, only the navigation's
        }
    }
}
