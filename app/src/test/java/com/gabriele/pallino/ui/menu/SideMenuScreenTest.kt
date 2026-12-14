package com.gabriele.pallino.ui.menu

import com.gabriele.pallino.data.TASKS_FIRST
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.centerLeft
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.gabriele.pallino.MainActivity
import com.gabriele.pallino.PallinoApp
import com.gabriele.pallino.data.DataEditor
import com.gabriele.pallino.data.PROJECT_EXAMS
import com.gabriele.pallino.data.ThemeMode
import com.gabriele.pallino.data.UNIVERSITY
import com.gabriele.pallino.data.demoStore
import com.gabriele.pallino.data.local.RoomPersistence
import com.gabriele.pallino.data.settings.AppTheme
import com.gabriele.pallino.data.settings.SavedNoteFilter
import com.gabriele.pallino.data.store
import com.gabriele.pallino.logic.NO_PROJECT
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

/** The real app and its side menu, on the demo's data. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h915dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SideMenuScreenTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<PallinoApp>()

    private var scenario: ActivityScenario<MainActivity>? = null

    private fun withTheMenu(pullToSearch: Boolean = true, test: (ActivityScenario<MainActivity>) -> Unit) {
        runBlocking { app.awaitOpen() }
        demoStore(RoomPersistence(app.database))
        app.store.apply {
            firstName = "Gabriele"
            lastName = "Groppo"
            selectSpaceScope(UNIVERSITY)
            navigation = TASKS_FIRST
            this.pullToSearch = pullToSearch
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            scenario = it
            test(it)
        }
    }

    /** What a tap does, as TalkBack says it. */
    private fun hasClickLabel(label: String) = SemanticsMatcher("tap: $label") { it.config.getOrNull(SemanticsActions.OnClick)?.label == label }

    /** Wait for the bar to reflect the choice. The drawer and individual tasks can already say "Exams". */
    private fun showsTitle(text: String) = rule.waitUntil(10_000) {
        rule.onAllNodes(hasText(text) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)).fetchSemanticsNodes().isNotEmpty()
    }
    /** Tasks of University is up, and Search isn't over it: one of its tasks, without a project, is shown. */
    private fun onTasks() = rule.waitUntil(10_000) {
        rule.onAllNodesWithText("Prepare slides for the reading group").fetchSemanticsNodes().isNotEmpty() && !onSearch()
    }
    private fun shows(text: String) = rule.waitUntil(10_000) { rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
    private fun described(text: String) =
        rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    /** The app saves off this thread too, and goes on on this one: until what it saved is [there]. */
    private fun saved(there: (DataEditor) -> Boolean) {
        repeat(100) {
            rule.waitForIdle()
            if (there(app.store)) return
            Thread.sleep(100)
        }
        throw AssertionError("not saved")
    }

    /** With PALLINO_SHOTS=<folder> in the environment, the screen as it is: a PNG in that folder, to look at. */
    private fun shot(name: String) {
        val dir = System.getenv("PALLINO_SHOTS")?.let(::File) ?: return
        rule.waitForIdle()
        dir.mkdirs()
        // the window drawn on a bitmap (captureToImage waits for a frame Robolectric doesn't draw)
        scenario?.onActivity { a ->
            val view = a.window.decorView
            val image = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(image))
            File(dir, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test fun theAppOpensOnTasksAndTheMenuPicksASpaceAndAProject() = withTheMenu { scenario ->
        onTasks()
        shot("0_tasks_university")
        rule.onNodeWithContentDescription("Menu: spaces and projects").performClick()
        described("All spaces, ")
        rule.onNodeWithContentDescription("All spaces, ", substring = true).performClick()
        showsTitle("All spaces")
        shot("1_tasks_all")
        rule.onNodeWithContentDescription("Menu: spaces and projects").performClick()
        described("All spaces, ")
        shot("2_menu")
        rule.onNodeWithContentDescription("Exams, ", substring = true).performClick()
        saved { it.overviewSpace == UNIVERSITY }
        assertEquals(PROJECT_EXAMS.value, app.store.taskFilters.project)
        assertEquals(PROJECT_EXAMS.value, app.store.noteFilters.project)
        showsTitle("Exams")
        shot("3_tasks_exams")

        // Notes shows the same space and project, and counts its notes in the menu
        rule.onNodeWithText("Notes").performClick()
        described("Algorithms – midterm topics")
        shot("4_notes_exams")
        rule.onNodeWithContentDescription("Menu: spaces and projects").performClick()
        rule.waitForIdle()
        shot("5_menu_notes")
        // Back closes the menu first, also while it is still coming in, and Notes stays
        scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
        described("Algorithms – midterm topics")
        rule.onNodeWithContentDescription("Menu: spaces and projects").performClick()
        rule.onAllNodesWithContentDescription("Inbox, ", substring = true)[0].performClick()
        saved { it.noteFilters.project == NO_PROJECT }
        rule.onNodeWithContentDescription("Menu: spaces and projects").performClick()
        rule.onNodeWithContentDescription("All spaces, ", substring = true).performClick()
        saved { it.overviewSpace == null }
        assertNull(app.store.noteFilters.project)
        showsTitle("All spaces")
    }

    @Test fun timelineFollowsTheMenuAndTheEyeShowsAllWithoutChangingTheProject() = withTheMenu {
        onTasks()
        rule.onNodeWithText("Timeline").performClick()
        described("Show all spaces on Timeline")
        rule.onNodeWithContentDescription("Menu: spaces and projects").performClick()
        described("Exams, ")
        rule.onNodeWithContentDescription("Exams, ", substring = true).performClick()
        showsTitle("Exams")
        rule.onNodeWithText("Chapters 6–7").assertExists()
        rule.onNodeWithText("Choose the vegetarian main").assertDoesNotExist()
        rule.onNodeWithText("Call the dentist").assertExists()
        rule.onNodeWithContentDescription("Complete: Call the dentist", substring = true).assertDoesNotExist()
        shot("timeline_project")

        rule.onNodeWithContentDescription("Show all spaces on Timeline").performClick()
        described("Restore menu selection")
        showsTitle("All spaces")
        rule.onNodeWithText("Choose the vegetarian main").assertExists()
        rule.onNodeWithContentDescription("Complete: Call the dentist", substring = true).assertExists()
        assertEquals(PROJECT_EXAMS.value, app.store.taskFilters.project)
        shot("timeline_eye")
        rule.onNodeWithText("Tasks").performClick()
        showsTitle("Exams")
        rule.onNodeWithText("Timeline").performClick()
        described("Restore menu selection")
        showsTitle("All spaces")
        rule.onNodeWithContentDescription("Restore menu selection").performClick()
        showsTitle("Exams")
        rule.onNodeWithText("Choose the vegetarian main").assertDoesNotExist()

        // A task outside Exams starts before the assignment and runs into it.
        runBlocking {
            val tasks = app.container.tasks
            val call = tasks.getTasks().single { it.title == "Call the dentist" }
            tasks.update(call.copy(time = "8:45 PM", duration = Duration.ofMinutes(30)))
        }
        shows("Overlaps")
        rule.onNodeWithContentDescription("Complete: Call the dentist", substring = true).assertDoesNotExist()
        shot("timeline_conflict")

        rule.onNodeWithContentDescription("Show all spaces on Timeline").performClick()
        described("Restore menu selection")
        rule.onNodeWithContentDescription("Menu: spaces and projects").performClick()
        described("Inbox, ")
        rule.onAllNodesWithContentDescription("Inbox, ", substring = true)[0].performClick()
        showsTitle("Inbox")
        rule.onNodeWithText("Chapters 6–7").assertDoesNotExist()
        rule.onNodeWithText("Submit Machine Learning assignment").assertExists()
        shot("timeline_inbox")
    }

    @Test fun aSpaceFoldedAwayStaysFoldedTheNextTimeTheAppOpens() = withTheMenu { first ->
        described("Menu: spaces and projects")
        rule.onNodeWithContentDescription("Menu: spaces and projects").performClick()
        rule.onNodeWithContentDescription("Close University").performClick()
        described("Open University")
        rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("Exams, ", substring = true).fetchSemanticsNodes().isEmpty() }
        rule.waitUntil(10_000) { File(app.noBackupFilesDir, "menu-folded-spaces.json").exists() }
        first.close()
        ActivityScenario.launch(MainActivity::class.java).use {
            scenario = it
            described("Menu: spaces and projects")
            rule.onNodeWithContentDescription("Menu: spaces and projects").performClick()
            described("Open University")
            rule.onAllNodesWithContentDescription("Exams, ", substring = true).assertCountEquals(0)
            // Personal was left open
            described("Close Personal")
        }
    }

    @Test fun theLogoInTheMenuOpensAboutPallinoAndAddsLogoOpensNothing() = withTheMenu {
        onTasks()
        rule.onNodeWithContentDescription("Menu: spaces and projects").performClick()
        described("All spaces, ")
        rule.onNode(hasClickLabel("About Pallino")).performClick()
        shows("Your data on this device")
        rule.onNodeWithText("Done").performClick()
        rule.waitUntil(10_000) { rule.onAllNodesWithText("Your data on this device").fetchSemanticsNodes().isEmpty() }
        // on Add the logo is only the logo
        scenario?.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        rule.onNodeWithContentDescription("Add").performClick()
        described("Close Add")
        rule.onNode(hasClickLabel("Pallino information")).assertDoesNotExist()
    }

    @Test fun thePlusOpensAddAsAPageThatClosesBackToTheList() = withTheMenu { scenario ->
        described("Menu: spaces and projects")
        rule.onNodeWithContentDescription("Menu: spaces and projects").performClick()
        rule.onNodeWithContentDescription("University, ", substring = true).performClick()
        shows("University")
        rule.onNodeWithText("Notes").performClick()
        described("Thesis ideas")
        rule.onNodeWithContentDescription("Add").performClick()
        described("Close Add")
        // from Notes, a note
        rule.onNodeWithContentDescription("Note, selected", substring = true).assertExists()
        shot("6_add_from_notes")
        rule.onNodeWithContentDescription("Close Add").performClick()
        described("Thesis ideas")
        // Back from Add goes back to the list too
        rule.onNodeWithContentDescription("Add").performClick()
        described("Close Add")
        scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        described("Thesis ideas")
    }

    @Test fun theMenuTakesTheThemesAndBothColours() = withTheMenu {
        app.store.theme = ThemeMode.Dark
        described("Menu: spaces and projects")
        rule.onNodeWithContentDescription("Menu: spaces and projects").performClick()
        described("All spaces, ")
        shot("7_menu_dark")
        rule.onNodeWithContentDescription("Close the menu").performClick()
        app.store.theme = ThemeMode.Light
        rule.waitForIdle()
        shot("8_tasks_low_colour")
        rule.onNodeWithContentDescription("Menu: spaces and projects").performClick()
        described("All spaces, ")
        shot("9_menu_low_colour")
        rule.onNodeWithContentDescription("Close the menu").performClick()
        app.store.appTheme = AppTheme.Fireworks
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Menu: spaces and projects").performClick()
        described("All spaces, ")
        shot("10_menu_fireworks")
    }

    @Test fun focusHasTheTomatoInTheBarJustLeftOfSearchAndNoPlus() = withTheMenu {
        onTasks()
        rule.onNodeWithText("Focus").performClick()
        described("Pomodoro")
        shot("11_focus")
        rule.onAllNodesWithContentDescription("Add").assertCountEquals(0)
        val tomato = rule.onNodeWithContentDescription("Pomodoro").fetchSemanticsNode().boundsInRoot
        val search = rule.onNodeWithContentDescription("Search").fetchSemanticsNode().boundsInRoot
        assertEquals(search.center.y, tomato.center.y, 1f)
        assertTrue(tomato.right <= search.left)
        rule.onNodeWithContentDescription("Pomodoro").performClick()
        described("Back to Focus")
    }

    @Test fun aTaskAddedFromAProjectGoesInIt() = withTheMenu {
        described("Menu: spaces and projects")
        rule.onNodeWithContentDescription("Menu: spaces and projects").performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Exams, ", substring = true).performClick()
        saved { it.taskFilters.project == PROJECT_EXAMS.value }
        // the list shows the project: the + takes it from there
        showsTitle("Exams")
        rule.onNodeWithContentDescription("Add").performClick()
        described("Close Add")
        // the project is on the tile, not written in the task
        shows("Exams")
        rule.onNode(hasSetTextAction()).performTextInput("Revise the graphs chapter")
        rule.onNodeWithContentDescription("Add task").performClick()
        saved { store -> store.tasks.any { it.title == "Revise the graphs chapter" && it.projectId == PROJECT_EXAMS } }
        // the next one goes there too
        rule.onNode(hasSetTextAction()).performTextInput("Book the oral exam")
        rule.onNodeWithContentDescription("Add task").performClick()
        saved { store -> store.tasks.any { it.title == "Book the oral exam" && it.projectId == PROJECT_EXAMS } }
    }

    /** A drag over the whole window, from and to shares of it. */
    private fun drag(fromX: Float, fromY: Float, toX: Float, toY: Float) {
        rule.onAllNodes(isRoot())[0].performTouchInput {
            swipe(Offset(width * fromX, height * fromY), Offset(width * toX, height * toY), durationMillis = 500)
        }
        rule.waitForIdle()
    }

    private fun onSearch() = rule.onAllNodesWithContentDescription("Search notes and tasks").fetchSemanticsNodes().isNotEmpty()
    private fun menuOpen() = rule.onAllNodes(hasContentDescription("All spaces, ", substring = true) and isDisplayedNode())
        .fetchSemanticsNodes().isNotEmpty()

    /** The menu is composed while closed too, out of the window at the left. */
    private fun isDisplayedNode() = SemanticsMatcher("in the window") { it.boundsInRoot.width > 0f && it.boundsInRoot.right > 0f }

    @Test fun aPullDownAtTheTopOpensSearchAndBackReturnsToThePage() = withTheMenu { scenario ->
        fun back() = scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        onTasks()
        drag(0.5f, 0.4f, 0.5f, 0.7f) // the list
        described("Search notes and tasks")
        back()
        onTasks()
        drag(0.5f, 0.15f, 0.5f, 0.4f) // the header, which doesn't scroll
        described("Search notes and tasks")
        back()
        onTasks()

        // not on a note's page, where pulling down is reading or writing: Back from it still goes to Notes
        rule.onNodeWithText("Notes").performClick()
        described("Thesis ideas")
        rule.onNodeWithContentDescription("Thesis ideas").performClick()
        shows("Federated learning")
        described("Back")
        drag(0.5f, 0.4f, 0.5f, 0.75f)
        drag(0.5f, 0.12f, 0.5f, 0.6f)
        assertFalse(onSearch())
        described("More: export, delete")
        shows("Federated learning")
        back()
        described("Menu: spaces and projects")
    }

    @Test fun turnedOffInProfileAPullDownOpensNothingAndSearchIsStillAtTheTop() = withTheMenu(pullToSearch = false) {
        onTasks()
        drag(0.5f, 0.4f, 0.5f, 0.7f) // the list
        drag(0.5f, 0.15f, 0.5f, 0.4f) // the header
        assertFalse(onSearch())
        onTasks()
        rule.onAllNodesWithContentDescription("Search")[0].performClick()
        described("Search notes and tasks")
    }

    @Test fun aPullThatScrolledTheListDoesNotOpenSearch() = withTheMenu {
        described("Menu: spaces and projects")
        rule.onNodeWithContentDescription("Menu: spaces and projects").performClick()
        rule.onNodeWithContentDescription("All spaces, ", substring = true).performClick()
        showsTitle("All spaces")
        drag(0.5f, 0.8f, 0.5f, 0.35f)
        drag(0.5f, 0.35f, 0.5f, 0.9f)
        assertFalse(onSearch())
    }

    @Test fun nothingOpensWhileTheFiltersAreOpen() = withTheMenu {
        onTasks()
        rule.onNodeWithContentDescription("Filters").performClick()
        shows("Hide completed")
        drag(0.5f, 0.55f, 0.5f, 0.85f)
        assertFalse(onSearch())
        drag(0.2f, 0.6f, 0.9f, 0.6f)
        assertFalse(menuOpen())
        rule.onNodeWithText("Hide completed").assertExists()
    }

    @Test fun aSwipeToTheRightOpensTheMenuAlsoFromATask() = withTheMenu {
        onTasks()
        val task = app.store.tasks.first { it.title == "Submit Machine Learning assignment" }
        assertFalse(menuOpen())
        rule.onNodeWithText(task.title).performTouchInput { swipe(centerLeft, Offset(width * 2f, centerY), durationMillis = 300) }
        rule.waitForIdle()
        rule.waitUntil(5_000) { menuOpen() }
        // swiped right, the task isn't completed
        assertFalse(app.store.tasks.first { it.id == task.id }.done)
        rule.onNodeWithContentDescription("Close the menu").performClick()
        rule.waitUntil(5_000) { !menuOpen() }
        // Notes has it too; a task's page doesn't
        rule.onNodeWithText("Notes").performClick()
        described("Thesis ideas")
        drag(0.3f, 0.7f, 0.95f, 0.7f)
        rule.waitUntil(5_000) { menuOpen() }
    }

    @Test fun theFiltersKeptAreInTheSheetAndTheHeaderSaysWhatIsFiltered() = withTheMenu {
        described("Menu: spaces and projects")
        rule.onNodeWithText("Notes").performClick()
        described("Filters")
        // no chips under the tabs: neither the tags nor the filters kept
        rule.onAllNodesWithContentDescription("Filter by #", substring = true).assertCountEquals(0)
        rule.onAllNodesWithContentDescription("New filter").assertCountEquals(0)
        rule.onNodeWithContentDescription("Filters").performClick()
        shows("Save filter")
        rule.onNodeWithText("Save filter").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Tags: #thesis").performScrollTo().performClick()
        saved { it.noteFilters.tag == "thesis" }
        // the sheet hears of it a moment after the store has it: on a busy machine (CI) a check at once came too early
        rule.waitUntil(10_000) { runCatching { rule.onNodeWithText("Save filter").assertIsEnabled() }.isSuccess }
        // naming it is left out: a dialog with a text field never lets Robolectric rest (Material's alone either)
        rule.onNodeWithText("Show 1 note").performClick()
        // under the title, what is filtered
        showsTitle("#thesis")
        app.store.apply { savedNoteFilters = savedNoteFilters.with(SavedNoteFilter("For the thesis", noteFilters)) }
        showsTitle("For the thesis")
        rule.onNodeWithContentDescription("Filters (active)").performClick()
        described("Filter For the thesis, selected")
        rule.onNodeWithContentDescription("Filter For the thesis, selected").performClick()
        saved { it.noteFilters.tag == null }
        described("Filter For the thesis")
        rule.onNodeWithContentDescription("Filter For the thesis").performClick()
        saved { it.noteFilters.tag == "thesis" }
    }
}
