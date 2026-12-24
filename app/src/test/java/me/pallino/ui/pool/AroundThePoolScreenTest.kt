package me.pallino.ui.pool

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.inspector.WindowInspector
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasTextExactly
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import me.pallino.MainActivity
import me.pallino.PallinoApp
import me.pallino.data.Note
import me.pallino.data.NoteId
import me.pallino.data.demoStore
import me.pallino.data.local.RoomPersistence
import me.pallino.data.store
import me.pallino.logic.notes.TASK_REF_OPEN
import me.pallino.logic.notes.taskRefLine
import me.pallino.ui.notePageShown
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The pages around the pool in the real app, on the demo's data, which has notes and tags: none of them speaks of either. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AroundThePoolScreenTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<PallinoApp>()

    private fun withTheDemo(test: (ActivityScenario<MainActivity>) -> Unit) {
        runBlocking { app.awaitOpen() }
        demoStore(RoomPersistence(app.database))
        app.store.firstName = "Ada"
        ActivityScenario.launch(MainActivity::class.java).use(test)
    }

    private fun shows(text: String) {
        rule.waitUntil(10_000) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        rule.waitForIdle()
    }

    private fun isTasksOnly() = listOf("note", "notes", "Tags", "Navigation bar", "Pull down for the path").forEach { word ->
        val whole = Regex("\\b$word\\b")
        val said = rule.onAllNodesWithText(word, substring = true).fetchSemanticsNodes().mapNotNull { n -> n.config.firstOrNull { it.key.name == "Text" }?.value?.toString() }.filter { whole.containsMatchIn(it) }
        assert(said.isEmpty()) { "speaks of $word: $said" }
    }

    /** With PALLINO_SHOTS=<folder> in the environment, the screen as it is: a PNG in that folder, to look at. */
    private fun ActivityScenario<MainActivity>.shot(name: String) {
        val dir = System.getenv("PALLINO_SHOTS")?.let(::File) ?: return
        rule.waitForIdle()
        onActivity { a ->
            val view = a.window.decorView
            val image = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(image)
            // what is open over the page is a window of its own
            WindowInspector.getGlobalWindowViews().forEachIndexed { i, window ->
                if (i > 0) canvas.drawColor(0x52000000)
                window.draw(canvas)
            }
            File(dir, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test fun theTimelineIsAFingerAwayAndGivesItBack() = withTheDemo { app ->
        rule.goFromPool("Timeline")
        isTasksOnly()
        shows("Anytime")
        app.shot("12-timeline")
        rule.onNodeWithText("Anytime").performClick()
        app.shot("12-anytime")
        rule.onNodeWithText("Anytime").performClick()
        // the spaces are at the bottom here too: the others' tasks are still at their time, faint
        rule.onNodeWithContentDescription("Space: All spaces").performClick()
        rule.onNode(hasTextExactly("University") and hasClickAction()).performClick()
        rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("Space: University").fetchSemanticsNodes().isNotEmpty() }
        rule.waitForIdle()
        app.shot("12-timeline-space")
        rule.onNodeWithContentDescription("Space: University").performClick()
        rule.onNodeWithText("All spaces").performClick()
        // no path at the top, and the tasks are where they were
        rule.onAllNodesWithText("~/", substring = true).assertCountEquals(0)
        rule.onAllNodesWithContentDescription("Back to the tasks").assertCountEquals(0)
        app.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        rule.onPage("Tasks")
    }

    @Test fun aNoteOpensFromTheNotesBesideTheTasksAndGivesThemBack() = withTheDemo { app ->
        rule.onPool()
        rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("Done: ", substring = true).fetchSemanticsNodes().isNotEmpty() }
        // from the middle of the page: the finger is on a task
        rule.onNode(isRoot()).performTouchInput { swipe(Offset(width * 0.8f, height * 0.5f), Offset(width * 0.05f, height * 0.5f), 250) }
        rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("Find a note or a task").fetchSemanticsNodes().isNotEmpty() }
        rule.waitUntil(10_000) { rule.onAllNodes(hasText("Federated learning", substring = true) and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }
        rule.waitForIdle()
        app.shot("19-notes-demo")
        rule.onAllNodes(hasText("Federated learning", substring = true) and hasClickAction()).onFirst().performClick()
        rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("Find a note or a task").fetchSemanticsNodes().isEmpty() }
        rule.waitForIdle()
        app.shot("19-note-open")
        app.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("Find a note or a task").fetchSemanticsNodes().isNotEmpty() }
        rule.waitForIdle()
        app.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        rule.onPool()
    }

    @Test fun theSpacesHaveANameAtTheTopAndSpeakOfTasksOnly() = withTheDemo { app ->
        rule.onPool()
        rule.onNodeWithContentDescription("Profile").performClick()
        shows("Spaces and people")
        isTasksOnly()
        // which Pallino it is, over the page
        rule.onNodeWithText("About").performScrollTo().performClick()
        shows("Your data on this device")
        rule.onAllNodesWithText("Version ", substring = true).onFirst().assertExists()
        app.shot("20-about")
        rule.onNodeWithText("Done").performClick()
        rule.waitUntil(10_000) { rule.onAllNodesWithText("Your data on this device").fetchSemanticsNodes().isEmpty() }
        rule.onNodeWithText("Spaces and people").performClick()
        rule.waitUntil(10_000) { rule.onAllNodesWithText("open task", substring = true).fetchSemanticsNodes().isNotEmpty() }
        rule.onNode(hasText("Spaces") and isHeading()).assertIsDisplayed()
        isTasksOnly()
        rule.onAllNodesWithText("Write a task, or find anything").assertCountEquals(0)
        rule.onNodeWithText("New space").assertIsDisplayed()
        app.shot("13-spaces")
        rule.onAllNodesWithText("University", substring = true).onFirst().performClick()
        shows("Colour and shape")
        rule.onAllNodesWithText("Write a task, or find anything").assertCountEquals(0)
        app.shot("13-space")
        rule.onNodeWithContentDescription("Back").performClick()
        rule.waitUntil(10_000) { rule.onAllNodes(hasText("Spaces") and isHeading()).fetchSemanticsNodes().isNotEmpty() }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Back").performClick()
        shows("Profile and settings")
    }

    @Test fun theDetailsOfATaskSpeakOfNeither() = withTheDemo { app ->
        rule.onPool()
        rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("Done: ", substring = true).fetchSemanticsNodes().isNotEmpty() }
        rule.onAllNodesWithText("Finalize charity dinner menu", substring = true).onFirst().performClick()
        shows("Details")
        rule.onNode(hasText("Details") and hasClickAction()).performClick()
        rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("Edit", substring = true).fetchSemanticsNodes().isNotEmpty() }
        isTasksOnly()
        app.shot("14-details")
        rule.onNodeWithContentDescription("Edit task").performClick()
        shows("Assigned to")
        app.shot("14-edit")
    }

    @Test fun theSettingsHaveWhatThereIsOfNotesAndNothingOfPagesNoLongerThere() = withTheDemo { app ->
        rule.goFromPool("Profile and settings")
        shows("Export all notes")
        listOf("Archived notes", "Templates", "Open notes", "Navigation bar", "Keyboard on Add", "Labs", "Developers", "API keys").forEach { rule.onAllNodesWithText(it).assertCountEquals(0) }
        app.shot("15-settings")
        rule.onNodeWithText("Ada", substring = true).performClick()
        shows("First name")
        app.shot("15-account")
        rule.onNodeWithContentDescription("Back").performClick()
        shows("Export all notes")
        rule.waitForIdle()
        rule.onNodeWithText("Export all notes").performScrollTo()
        app.shot("16-settings-notes")
    }

    @Test fun whatIsForOtherProgramsIsAPageOfItsOwnUnderTheUsersPicture() = withTheDemo { app ->
        rule.onPool()
        rule.onNodeWithContentDescription("Profile").performClick()
        shows("Connections")
        app.shot("21-user")
        rule.onNodeWithText("Connections").performScrollTo().performClick()
        shows("API keys")
        rule.onNodeWithText("Pallino Cloud", substring = true).assertIsDisplayed()
        app.shot("21-connections")
        rule.onNodeWithContentDescription("Back").performClick()
        shows("Profile and settings")
    }

    @Test fun theNoteOfTheDayIsATapAwayAndIsThereAgain() = withTheDemo { app ->
        rule.goFromPool("Notes")
        rule.onNodeWithContentDescription("Today’s note").performClick()
        rule.waitUntil(10_000) { rule.notePageShown() }
        rule.onNodeWithContentDescription("Note").performTextInput("A quiet day.")
        app.shot("22-day")
        app.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        rule.waitUntil(10_000) { rule.onAllNodesWithText("A quiet day.").fetchSemanticsNodes().isNotEmpty() }
        rule.onPage("Notes")
        rule.onNodeWithContentDescription("Today’s note").performClick()
        rule.waitUntil(10_000) { rule.notePageShown() }
        rule.onNodeWithText("A quiet day.").assertIsDisplayed()
    }

    @Test fun theNoteKeepsItsTextAsTasksAreMadeCheckedAndDetached() = withTheDemo { scenario ->
        val body = "Trip agenda\n\n- [ ] Visit museum\n- Lunch with **Ada**"
        val note = app.store.addNote(Note(NoteId.new(), app.store.spaces.first().id, "Plan", body))
        rule.goFromPool("Notes")
        val title = hasText("Trip agenda", substring = true) and hasClickAction()
        rule.waitUntil(10_000) { rule.onAllNodes(title).fetchSemanticsNodes().isNotEmpty() }
        rule.onAllNodes(title).onFirst().performClick()
        rule.waitUntil(10_000) { rule.notePageShown() }
        scenario.shot("note-unlocked")
        rule.onNodeWithContentDescription("Locked").performClick()
        scenario.shot("note-locked")
        rule.onNodeWithContentDescription("Linked tasks").performClick()
        rule.onNodeWithText("New task").performTextInput("Buy tickets")
        rule.onNodeWithContentDescription("Add task").performClick()
        rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("Mark as done: Buy tickets").fetchSemanticsNodes().isNotEmpty() }
        rule.waitForIdle()
        scenario.shot("linked-tasks")
        rule.onNodeWithContentDescription("Mark as done: Buy tickets").assertIsDisplayed().performClick()
        rule.waitForIdle()
        rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("Mark as not done: Buy tickets").fetchSemanticsNodes().isNotEmpty() }
        scenario.shot("linked-after-toggle")
        assertEquals(true, app.store.tasks.single { it.noteId == note.id }.done)
        rule.onNodeWithText("Buy tickets").performClick()
        shows("Priority")
        rule.onNodeWithText("Take off this note").performScrollTo().performClick()
        rule.waitUntil(10_000) { rule.waitForIdle(); app.store.tasks.any { it.title == "Buy tickets" && it.done && it.noteId == null } }
        assertEquals(body, app.store.note(note.id)!!.body)
    }

    @Test fun detachingFromTheListLeavesALegacyBlockAlone() = withTheDemo {
        val task = app.store.tasks.first { !it.done && it.parentId == null }
        val text = "Existing block\n\n" + taskRefLine(task.id, task.title)
        val note = app.store.addNote(Note(NoteId.new(), task.space, "Plan", text))
        app.store.attachTask(task.id, note.id)
        rule.goFromPool("Notes")
        val title = hasText("Existing block", substring = true) and hasClickAction()
        rule.waitUntil(10_000) { rule.onAllNodes(title).fetchSemanticsNodes().isNotEmpty() }
        rule.onAllNodes(title).onFirst().performClick()
        rule.waitUntil(10_000) { rule.notePageShown() }
        rule.onNodeWithContentDescription("Linked tasks").performClick()
        rule.onNodeWithContentDescription("Mark as done: " + task.title).assertIsDisplayed()
        rule.onAllNodesWithText(task.title).onLast().performClick()
        shows("Priority")
        rule.onNodeWithText("Take off this note").performScrollTo().performClick()
        rule.waitUntil(10_000) { rule.waitForIdle(); app.store.task(task.id)?.noteId == null }
        rule.onNodeWithContentDescription("Back").performClick()
        rule.waitUntil(10_000) { !rule.notePageShown() }
        assertEquals(text, app.store.note(note.id)!!.body)
    }

    @Test fun aTaskInANoteOpensTheSheetItHasInTheList() = withTheDemo { scenario ->
        val task = app.store.tasks.first { !it.done && it.parentId == null }
        val note = app.store.addNote(Note(NoteId.new(), task.space, "Plan", "What is left\n\n" + taskRefLine(task.id, task.title)))
        rule.goFromPool("Notes")
        rule.waitUntil(10_000) { rule.onAllNodes(hasText("What is left", substring = true) and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }
        rule.onAllNodes(hasText("What is left", substring = true) and hasClickAction()).onFirst().performClick()
        rule.waitUntil(10_000) { rule.notePageShown() }
        rule.waitForIdle()
        rule.onNodeWithText(task.title).performClick()
        shows("Priority")
        scenario.shot("24-note-task")
        rule.onNodeWithText("!!! Urgent").performScrollTo().performClick()
        rule.waitUntil(10_000) { app.store.tasks.first { it.id == task.id }.prio == 1 }
        rule.onNodeWithText("Take off this note").performScrollTo().performClick()
        rule.waitUntil(10_000) { rule.onAllNodesWithText("Taken off the note").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithContentDescription("Note").performClick()
        rule.onNodeWithContentDescription("Formatting").assertIsDisplayed()
        scenario.shot("25-note-bar")
        // left, what is written in it is saved
        rule.onNodeWithContentDescription("Back").performClick()
        rule.waitUntil(10_000) { rule.waitForIdle(); TASK_REF_OPEN !in app.store.note(note.id)!!.body }
        assertEquals(task.title, app.store.tasks.first { it.id == task.id }.title)
    }
}
