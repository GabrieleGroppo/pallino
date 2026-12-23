package me.pallino.ui.theme

import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.hasContentDescription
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
import me.pallino.data.Note
import me.pallino.data.NoteId
import me.pallino.data.UNIVERSITY
import me.pallino.data.demoStore
import me.pallino.data.local.RoomPersistence
import me.pallino.data.settings.AppSettings
import me.pallino.data.settings.AppTheme
import me.pallino.data.settings.NotesLayout
import me.pallino.data.store
import kotlinx.coroutines.runBlocking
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
 * Profile → Theme in the real app, on the demo's data: what it changes; and Notes as a list (⋯ → Show as list).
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

    /** Notes of University is up: its folders are shown, Exams among them. */
    private fun onNotes() {
        rule.goFromPool("Notes")
        rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("Folder University, ", substring = true).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithContentDescription("Folder University, ", substring = true).performClick()
        rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("Folder Exams", substring = true).fetchSemanticsNodes().isNotEmpty() }
    }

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

    @Test fun aProjectIsAHashtagInTheTasksAndAFolderInNotes() = withTheApp {
        rule.onPool()
        rule.onNodeWithContentDescription("#Exams, ", substring = true).performScrollTo().performClick()
        until { rule.onAllNodes(hasContentDescription("#Exams, ", substring = true) and isSelected()).fetchSemanticsNodes().size == 1 }
        shot("4_project")
        onNotes()
        // the path is the page's title
        rule.onAllNodesWithText("University").onFirst().assertExists()
        rule.onNodeWithContentDescription("Folder Exams", substring = true).performClick()
        described("Algorithms – midterm topics")
        until { rule.onAllNodes(hasText("Exams") and isHeading()).fetchSemanticsNodes().size == 1 } // the folder is open
        shot("5_notes_project")
    }

    @Test fun notesShowAsAListUnlessCardsAreChosenFromTheMoreMenu() = withTheApp {
        app.store.addNote(Note(NoteId(""), UNIVERSITY, "Library", "Return the library books\n\n#reading"))
        app.store.addNote(Note(NoteId(""), UNIVERSITY, "Lab", "Meet the research group in the lab to plan next month's experiments and order supplies.\n\n#research"))
        onNotes()
        described("Thesis ideas")
        described("Lab")
        // from the folders to every note of the space
        rule.onNodeWithText("All 4 notes").performClick()
        rule.waitUntil(10_000) { rule.onAllNodesWithText("Folders").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(NotesLayout.List, app.store.notesLayout) // the default
        rule.waitForIdle()
        shot("notes_list")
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
        rule.onNodeWithContentDescription("Thesis ideas").performClick()
        rule.waitUntil(10_000) { rule.notePageShown() }
        assertEquals(NotesLayout.List, app.store.notesLayout) // a note opened from the list leaves it a list
        rule.onNodeWithContentDescription("Back").performClick()
        described("Thesis ideas")
        rule.onNodeWithContentDescription("More: import, templates, archive").performClick()
        rule.onNodeWithText("Show as grid").performClick()
        saved { it.notesLayout == NotesLayout.Grid }
        // saved first, drawn after: until the two cards are on one row
        until { listOf("Lab", "Library").map { rule.onNodeWithContentDescription(it).fetchSemanticsNode().boundsInRoot.top }.distinct().size == 1 }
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
        onNotes()
        val university = app.store.spaces.first { it.id == UNIVERSITY }
        for (theme in listOf(AppTheme.Dracula, AppTheme.Pallino)) {
            choose { it.copy(appTheme = theme) }
            until { Appearance.appTheme == theme }
            assertEquals(Integer.toHexString(university.container.toArgb()), Integer.toHexString(field()))
            // the field only: the bar around it is the theme's
            assertEquals(Integer.toHexString(WorkspaceInk.Toolbar.toArgb()), Integer.toHexString(pixel(3f, 4f)))
            shot("path_${theme.name.lowercase()}")
        }
        // out of the spaces, the theme's own
        rule.onNodeWithText("notes").performClick()
        rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("Folder University, ", substring = true).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(Integer.toHexString(Ink.Chip.toArgb()), Integer.toHexString(field()))
    }

    @Test fun tasksNotesAndANote() = withTheApp { scenario ->
        rule.onPool()
        shot("1_tasks")
        onNotes()
        described("Thesis ideas")
        shot("2_notes")
        rule.onNodeWithContentDescription("Thesis ideas").performClick()
        rule.waitUntil(10_000) { rule.notePageShown() }
        shot("3_note")
        scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        described("Thesis ideas")
    }
}
