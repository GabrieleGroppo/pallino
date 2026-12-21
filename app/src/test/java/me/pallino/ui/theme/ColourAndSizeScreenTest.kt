package me.pallino.ui.theme

import me.pallino.ui.hasClickLabel
import me.pallino.ui.notePageShown
import me.pallino.data.TASKS_FIRST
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
import me.pallino.data.Note
import me.pallino.data.NoteId
import me.pallino.data.UNIVERSITY
import me.pallino.data.demoStore
import me.pallino.data.local.RoomPersistence
import me.pallino.data.settings.AppSettings
import me.pallino.data.settings.AppTheme
import me.pallino.data.settings.ColourMode
import me.pallino.data.settings.NotesLayout
import me.pallino.data.store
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

    private fun shows(text: String) = rule.waitUntil(10_000) { rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
    /** The theme [name] in Profile: the page scrolled down to the themes, then their row sideways to it. */
    private fun pickTheme(name: String) {
        shows(name) // Profile is up: on a slow machine it isn't yet when the menu's tap returns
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

    /** Tasks of University is up: its folders are shown, Exams among them. */
    private fun onTasks() = rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("Folder Exams", substring = true).fetchSemanticsNodes().isNotEmpty() }

    @Test fun profileChoosesDraculaAtTheEndOfTheThemesRow() = withTheApp {
        onTasks()
        rule.onNodeWithContentDescription("Home").performClick()
        described("Profile")
        rule.onNodeWithContentDescription("Profile").performClick()
        // the last of the row, reached by scrolling it sideways
        pickTheme("Dracula")
        saved { it.appTheme == AppTheme.Dracula && it.colour == ColourMode.Low }
        until { DisplayFamily == CodeFamily } // its titles in JetBrains Mono
    }

    @Test fun profileChoosesFireworksForAllTheColours() = withTheApp {
        onTasks()
        assertEquals(ColourMode.Low, app.store.colour)
        rule.onNodeWithContentDescription("Home").performClick()
        described("Profile")
        rule.onNodeWithContentDescription("Profile").performClick()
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

    @Test fun aFolderOpensItsProjectInTasksAndNotes() = withTheApp {
        onTasks()
        choose { it.copy(appTheme = AppTheme.Fireworks) }
        until { Appearance.colour == ColourMode.Extra }
        // the path is the page's title; the navigation bar alone says "Tasks"
        rule.onAllNodesWithText("University").onFirst().assertExists()
        rule.onAllNodesWithText("Tasks").assertCountEquals(1)
        rule.onNodeWithContentDescription("Folder Exams", substring = true).performClick()
        until { rule.onAllNodes(hasText("Exams") and isHeading()).fetchSemanticsNodes().size == 1 } // in the path, which is the title
        shot("high_4_project")
        rule.onNodeWithText("Notes").performClick()
        described("Algorithms – midterm topics")
        rule.onAllNodes(hasText("Exams") and isHeading()).assertCountEquals(1)
        shot("high_5_notes_project")
    }

    @Test fun notesShowAsAListUnlessCardsAreChosenFromTheMoreMenu() = withTheApp {
        onTasks()
        app.store.addNote(Note(NoteId(""), UNIVERSITY, "Library", "Return the library books\n\n#reading"))
        app.store.addNote(Note(NoteId(""), UNIVERSITY, "Lab", "Meet the research group in the lab to plan next month's experiments and order supplies.\n\n#research"))
        rule.onNodeWithText("Notes").performClick()
        described("Thesis ideas")
        described("Lab")
        // from the folders to every note of the space
        rule.onNodeWithText("All 4 notes").performClick()
        rule.waitUntil(10_000) { rule.onAllNodesWithText("Folders").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(NotesLayout.List, app.store.notesLayout) // the default
        rule.waitForIdle()
        shot("notes_list_low")
        // the one written last first, with the same gap all along
        val density = app.resources.displayMetrics.density
        val library = rule.onNodeWithContentDescription("Library").fetchSemanticsNode().boundsInRoot
        val thesis = rule.onNodeWithContentDescription("Thesis ideas").fetchSemanticsNode().boundsInRoot
        val lab = rule.onNodeWithContentDescription("Lab").fetchSemanticsNode().boundsInRoot
        val algo = rule.onNodeWithContentDescription("Algorithms – midterm topics").fetchSemanticsNode().boundsInRoot
        assertTrue(library.height < thesis.height)
        assertEquals(8f, (library.top - lab.bottom) / density, 1f)
        assertEquals(8f, (thesis.top - library.bottom) / density, 1f)
        assertEquals(8f, (algo.top - thesis.bottom) / density, 1f)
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
        val left = rule.onNodeWithContentDescription("Lab").fetchSemanticsNode().boundsInRoot
        val right = rule.onNodeWithContentDescription("Library").fetchSemanticsNode().boundsInRoot
        val next = rule.onNodeWithContentDescription("Thesis ideas").fetchSemanticsNode().boundsInRoot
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

    /** The colour of the path's field, after the path. */
    private fun field(): Int {
        val path = rule.onNode(hasClickLabel("Go to folder")).fetchSemanticsNode().boundsInRoot
        val density = app.resources.displayMetrics.density
        return pixel(path.right / density - 12f, path.center.y / density)
    }

    @Test fun thePathsFieldTakesTheColourOfTheSpaceItIsIn() = withTheApp {
        onTasks()
        val university = app.store.spaces.first { it.id == UNIVERSITY }
        for (theme in listOf(AppTheme.Fireworks, AppTheme.Pallino)) {
            choose { it.copy(appTheme = theme) }
            until { (theme == AppTheme.Fireworks) == (Appearance.colour == ColourMode.Extra) }
            assertEquals(Integer.toHexString(university.container.toArgb()), Integer.toHexString(field()))
            // the field only: the bar around it is the theme's
            assertEquals(Integer.toHexString(WorkspaceInk.Toolbar.toArgb()), Integer.toHexString(pixel(3f, 4f)))
            shot("path_${theme.name.lowercase()}")
        }
        // out of the spaces, the theme's own
        rule.onNodeWithText("tasks").performClick()
        rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("Folder University, ", substring = true).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(Integer.toHexString(Ink.Chip.toArgb()), Integer.toHexString(field()))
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
