package me.pallino.ui.pool

import android.Manifest
import android.app.Application
import android.content.ComponentName
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.speech.RecognitionService
import android.speech.SpeechRecognizer
import android.view.View
import android.view.inspector.WindowInspector
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescriptionExactly
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasImeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import me.pallino.data.NoteId
import me.pallino.data.TaskId
import me.pallino.data.settings.TaskGrouping
import me.pallino.ui.LocalClock
import me.pallino.ui.LocalToday
import me.pallino.ui.Toaster
import me.pallino.ui.common.Messages
import me.pallino.ui.theme.PallinoTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSpeechRecognizer
import java.io.File

/** The pool used as one would: written on, ticked, looked through. With PALLINO_SHOTS set, each step leaves its picture. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PoolScreenTest {
    @get:Rule val rule = createComposeRule()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val models = ViewModelStore()
    @After fun cleanUp() { models.clear(); scope.cancel() }

    private lateinit var view: View
    private lateinit var model: PoolViewModel
    private val went = mutableListOf<UserPlace>()
    private val tasks = mutableListOf<TaskId>()
    private val notes = mutableListOf<NoteId>()
    private var focused = 0

    private fun show(s: PoolSample, fontScale: Float = 1f) {
        val messages = Messages(scope)
        model = s.model(scope, messages).also { models.put("pool", it) }
        val notesModel = s.notesModel(messages).also { models.put("notes", it) }
        rule.setContent {
            view = LocalView.current
            CompositionLocalProvider(LocalClock provides s.clock, LocalToday provides s.today, LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                PallinoTheme { PoolRoute(model, notesModel, Toaster(), onWriting = {}, onOpenTask = { tasks += it }, onOpenNote = { notes += it }, onGo = { went += it }, onFocus = { focused++ }) { at ->
                    Column(Modifier.padding(top = 60.dp)) {
                        Text("The days of ${at.space?.value ?: "all"}${if (at.projects != null) ", one project" else ""}")
                        at.chosen()
                    }
                } }
            }
        }
        until { !model.uiState.value.isLoading }
        rule.waitForIdle()
    }

    private fun shot(name: String) {
        val dir = System.getenv("PALLINO_SHOTS") ?: return
        File(dir).mkdirs()
        rule.waitForIdle()
        rule.runOnIdle {
            val image = Bitmap.createBitmap(view.rootView.width, view.rootView.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(image)
            WindowInspector.getGlobalWindowViews().forEachIndexed { i, root ->
                if (i > 0) canvas.drawColor(0x52000000)
                root.draw(canvas)
            }
            File(dir, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    /** Waits for [what], letting what the models post to the main thread arrive. */
    private fun until(what: () -> Boolean) = rule.waitUntil(10_000) { rule.waitForIdle(); what() }

    private val line get() = rule.onNodeWithContentDescription("Write a task, or find anything")
    private fun write(text: String) {
        line.performTextInput(text)
        until { model.uiState.value.reading?.text == text }
        rule.waitForIdle()
    }

    private fun space(now: String) = rule.onNodeWithContentDescription("Space: $now")
    private fun inSpace(name: String?) { until { model.uiState.value.space?.name == name }; rule.waitForIdle() }

    @Test fun theListIsDividedByWhatIsChosenAndAProjectOpensFromItsTitle() {
        show(PoolSample())
        rule.onNodeWithText("Wednesday 23 December").assertIsDisplayed()
        rule.onNodeWithText("1 overdue, 2 today").assertIsDisplayed()
        rule.onNodeWithText("Overdue").assertIsDisplayed()
        rule.onAllNodesWithText("Check the figures").assertCountEquals(0) // under its task
        shot("1-pool")
        rule.onNodeWithContentDescription("By day").assertIsSelected()
        rule.onNodeWithContentDescription("By priority").performClick()
        until { model.uiState.value.grouping == TaskGrouping.Priority }
        rule.onNodeWithText("!!! Urgent").assertIsDisplayed()
        shot("2-priority")
        rule.onNodeWithContentDescription("By project").assertIsNotSelected().performClick()
        until { model.uiState.value.grouping == TaskGrouping.Project }
        rule.onNodeWithContentDescription("By project").assertIsSelected()
        rule.onAllNodesWithText("Overdue").assertCountEquals(0)
        shot("2-project")
        rule.onNode(hasText("#Thesis") and isHeading()).performClick()
        until { model.uiState.value.tag != null }
        // only its tasks, by day, until its name is taken off
        rule.onNodeWithText("Finish chapter 3").assertIsDisplayed()
        rule.onAllNodesWithText("Pay the electricity bill").assertCountEquals(0)
        rule.onAllNodesWithContentDescription("By project").assertCountEquals(0)
        shot("2-tag")
        rule.onNodeWithContentDescription("Only #Thesis, 2 to do. Show everything").performClick()
        until { model.uiState.value.place.isAll }
        rule.onNodeWithText("Pay the electricity bill").assertIsDisplayed()
        rule.onNodeWithContentDescription("By project").assertIsSelected()
    }

    @Test fun aSpaceIsTheSamePageWithItsTasksOnly() {
        show(PoolSample())
        space("All spaces").performClick()
        rule.waitForIdle()
        shot("3-spaces")
        rule.onNodeWithText("Rotaract").performClick()
        inSpace("Rotaract")
        // its name is where the day was, over what there is to do in it
        rule.onNode(hasText("Rotaract") and isHeading()).assertIsDisplayed()
        rule.onNodeWithText("Nothing for today").assertIsDisplayed()
        rule.onAllNodesWithText("Finish chapter 3").assertCountEquals(0)
        rule.onNodeWithContentDescription("Profile").assertIsDisplayed()
        // gone to one, the others are away
        rule.onAllNodesWithText("Personal").assertCountEquals(0)
        shot("3-space")
        back()
        inSpace(null)
        rule.onNodeWithText("Finish chapter 3").assertIsDisplayed()
        rule.onNodeWithText("Wednesday 23 December").assertIsDisplayed()
    }

    private fun back() {
        rule.runOnUiThread { (view.context as ComponentActivity).onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
    }

    @Test fun theDaysHaveTheSameLineAndWhatIsChosenInTheTasks() {
        val s = PoolSample()
        show(s)
        swipe(right = true)
        rule.onNodeWithText("The days of all").assertIsDisplayed()
        // chosen there, the space is the one of the tasks too
        space("All spaces").performClick()
        rule.onNodeWithText("Rotaract").performClick()
        inSpace("Rotaract")
        rule.onNodeWithText("The days of ${s.club.id.value}").assertIsDisplayed()
        // written there, it goes to that space, and the days are there again
        write("Buy balloons")
        rule.onAllNodesWithText("The days", substring = true).assertCountEquals(0) // under what is found like it
        rule.addFromLine()
        until { s.tasks.tasks.value.any { it.title == "Buy balloons" } }
        until { rule.onAllNodesWithText("The days", substring = true).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(s.club.id, s.task("Buy balloons").space)
        swipe(right = false)
        rule.onNode(hasText("Rotaract") and isHeading()).assertIsDisplayed()
        rule.onNodeWithText("Buy balloons").assertIsDisplayed()
        // a project opened from the days shows its tasks; the days then are of it, until its name is taken off
        swipe(right = true)
        write("#charity-dinner")
        until { model.uiState.value.reading?.opens != null }
        line.performImeAction()
        until { model.uiState.value.tag != null }
        rule.waitForIdle()
        rule.onNodeWithText("Send the invitations").assertIsDisplayed()
        swipe(right = true)
        rule.onNodeWithText("The days of all, one project").assertIsDisplayed()
        rule.onAllNodesWithContentDescription("Only #Charity-dinner", substring = true).onFirst().performClick()
        until { model.uiState.value.tag == null }
        rule.onNodeWithText("The days of all").assertIsDisplayed()
        back()
        rule.onNodeWithText("Finish chapter 3").assertIsDisplayed()
    }

    @Test fun theMarksOverTheLineAreThereOnlyWhileThePageChanges() {
        show(PoolSample())
        fun mark(page: String) = rule.onNode(hasContentDescriptionExactly(page) and isSelectable())
        fun none() = until { rule.onAllNodes(isSelectable() and hasContentDescriptionExactly("Tasks")).fetchSemanticsNodes().isEmpty() }
        none()
        rule.mainClock.autoAdvance = false
        rule.onNode(isRoot()).performTouchInput { down(Offset(width * 0.3f, height * 0.145f)); repeat(8) { moveBy(Offset(width * 0.08f, 0f)) } }
        rule.mainClock.advanceTimeBy(200)
        mark("Tasks").assertExists()
        shot("23-marks")
        rule.onNode(isRoot()).performTouchInput { up() }
        rule.mainClock.advanceTimeBy(800)
        mark("Timeline").assertIsSelected()
        // a tap on them goes there too, as long as they are there
        mark("Notes").assertIsNotSelected().performClick()
        rule.mainClock.advanceTimeBy(800)
        mark("Notes").assertIsSelected()
        rule.mainClock.autoAdvance = true
        shows("3 notes")
        none()
    }

    @Test fun twoTapsOnTheButtonAreAllTheSpacesAgain() {
        show(PoolSample())
        space("All spaces").performClick()
        rule.onNodeWithText("University").performClick()
        inSpace("University")
        space("University").performTouchInput { click(); advanceEventTime(80); click() }
        inSpace(null)
        rule.onAllNodesWithText("Personal").assertCountEquals(0) // the list went away with it
        // one only opens the list, at once
        space("All spaces").performClick()
        rule.onNodeWithText("Personal").assertIsDisplayed()
    }

    @Test fun heldTheButtonGoesFromOneSpaceToAnotherInOneMovement() {
        show(PoolSample())
        // from the button up: all of them, then Personal, University and Rotaract
        fun slide(now: String, to: Int) = space(now).performTouchInput {
            down(center)
            moveTo(Offset(centerX, -16.dp.toPx() - 52.dp.toPx() * (to + 0.5f)))
            up()
        }
        slide("All spaces", 2)
        inSpace("University")
        slide("University", 3)
        inSpace("Rotaract")
        slide("Rotaract", 0)
        inSpace(null)
        rule.onAllNodesWithText("Personal").assertCountEquals(0)
        // tapped, they stay until something else is
        space("All spaces").performClick()
        rule.onNodeWithText("Personal").assertIsDisplayed()
        space("All spaces").performClick()
        rule.onAllNodesWithText("Personal").assertCountEquals(0)
        // or until one writes
        space("All spaces").performClick()
        line.performClick()
        rule.waitForIdle()
        rule.onAllNodesWithText("Personal").assertCountEquals(0)
    }

    @Test fun withTheCursorOnTheLineNothingIsOverItAndTheButtonSaysWhereItGoes() {
        val s = PoolSample()
        show(s)
        space("All spaces").performClick()
        rule.onNodeWithText("University").performClick()
        inSpace("University")
        line.performClick()
        rule.onNodeWithContentDescription("Write a task, or find anything").assertIsFocused()
        // the spaces are only behind their button
        listOf("Personal", "Rotaract").forEach { rule.onAllNodesWithText(it).assertCountEquals(0) }
        shot("5-cursor")
        // it says where, and changes it without losing the words
        write("Return the books")
        rule.onNodeWithContentDescription("Goes in University").performClick()
        rule.onNodeWithText("Personal").performClick()
        until { model.uiState.value.picked == s.home.id }
        assertEquals("Return the books", model.draft.line.text)
        rule.addFromLine()
        until { s.tasks.tasks.value.any { it.title == "Return the books" } }
        assertEquals(s.home.id, s.task("Return the books").space)
    }

    private fun swipe(right: Boolean) {
        rule.onNode(isRoot()).performTouchInput {
            val (from, to) = if (right) 0.3f to 0.95f else 0.7f to 0.05f
            // on the title of a section: a task has a swipe of its own
            swipe(Offset(width * from, height * 0.145f), Offset(width * to, height * 0.145f), 250)
        }
        rule.waitForIdle()
    }

    @Test fun theDaysAreAtTheLeftAndTheUserBehindTheirPicture() {
        show(PoolSample())
        swipe(right = true)
        rule.onNodeWithText("The days of all").assertIsDisplayed()
        swipe(right = false)
        rule.onNodeWithText("Overdue").assertIsDisplayed()
        // also while one is about to write
        line.performClick()
        rule.onNodeWithContentDescription("Profile").performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Pallino").assertIsDisplayed()
        rule.onAllNodesWithText("overdue", substring = true).assertCountEquals(1) // the number, and no more
        rule.onNodeWithContentDescription("University, 1 of 3 done").assertIsDisplayed()
        // nothing speaks of notes, nor is there anything to write on
        rule.onAllNodesWithText("note", substring = true, ignoreCase = true).assertCountEquals(0)
        rule.onAllNodesWithContentDescription("Write a task, or find anything").assertCountEquals(0)
        shot("4-profile")
        rule.onNodeWithText("Spaces and people").performClick()
        rule.onNodeWithText("About").performScrollTo().performClick()
        assertEquals(listOf(UserPlace.Spaces, UserPlace.About), went)
        rule.onNodeWithContentDescription("Back to the tasks").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Overdue").assertIsDisplayed()
        rule.onAllNodesWithText("Profile and settings").assertCountEquals(0)
        rule.onNodeWithContentDescription("Profile").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Profile and settings").assertIsDisplayed()
        back()
        rule.onAllNodesWithText("Profile and settings").assertCountEquals(0)
        line.assertIsDisplayed()
    }

    private val noteLine get() = rule.onNodeWithContentDescription("Find a note or a task")
    private fun shows(text: String) = until { rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    @Test fun theNotesAreAtTheRightFromAnywhereAlsoFromATask() {
        val s = PoolSample()
        show(s)
        rule.onNodeWithText("Finish chapter 3").performTouchInput { swipe(center, Offset(center.x - 260.dp.toPx(), center.y), 250) }
        rule.waitForIdle()
        shows("3 notes")
        rule.onNode(hasText("Notes") and isHeading()).assertIsDisplayed()
        rule.onAllNodesWithText("Wednesday 23 December").assertCountEquals(0)
        // two cards beside each other, each with its project and its day
        val (left, right) = listOf("The tables go in the appendix.", "Levi").map { rule.onNode(hasText(it) and hasClickAction()).fetchSemanticsNode().boundsInRoot }
        assertTrue("$left, $right", left.right < right.left && left.top == right.top)
        listOf("Today", "Tue", "13 Nov").forEach { rule.onNode(hasText(it) and hasText(if (it == "13 Nov") "Personal" else "#Thesis")).assertIsDisplayed() }
        shot("17-notes")
        rule.onAllNodesWithContentDescription("Filters").onLast().performClick()
        rule.onNodeWithText("With unchecked items").performClick()
        shows("Show 1 note")
        shot("23-filters-notes")
        rule.onNodeWithText("All items checked").performClick()
        shows("Show 0 notes")
        rule.onNodeWithText("Show 0 notes").performClick()
        rule.onNodeWithText("Take the filters off").performClick()
        shows("3 notes")
        rule.onNodeWithText("The plumber's number is on the boiler itself.").performClick()
        assertEquals(listOf(NoteId("n3")), notes)
        // the space chosen is that of the tasks too
        space("All spaces").performClick()
        rule.onNodeWithText("University").performClick()
        inSpace("University")
        shows("2 notes")
        rule.onAllNodesWithText("The plumber's number is on the boiler itself.").assertCountEquals(0)
        shot("17-notes-space")
        back()
        rule.onNodeWithText("Finish chapter 3").assertIsDisplayed()
        rule.onAllNodesWithText("Pay the electricity bill").assertCountEquals(0)
    }

    @Test fun thePageDecidesWhatTheSameQueryFindsAndSaves() {
        val s = PoolSample()
        show(s)
        val phrase = "Call Ada today #thesis"
        write("boiler")
        shows("Call the plumber about the boiler")
        rule.onAllNodesWithText("Boiler").assertCountEquals(0)
        shot("search-task")
        rule.onNodeWithContentDescription("Clear").performClick()
        write(phrase)
        shows("#Thesis")
        shot("input-task")
        rule.addFromLine()
        shows("Call Ada")
        assertEquals(s.today, s.task("Call Ada").day)
        assertEquals(s.thesis.id, s.task("Call Ada").projectId)
        shot("saved-task")
        swipe(right = false)
        shows("3 notes")
        noteLine.performTextInput("boiler")
        shows("The plumber's number is on the boiler itself.")
        until { rule.onAllNodesWithText("Ginzburg", substring = true).fetchSemanticsNodes().isEmpty() }
        rule.onAllNodesWithText("Call the plumber about the boiler").assertCountEquals(0)
        shot("search-note")
        rule.onNodeWithContentDescription("Clear").performClick()
        shows("3 notes")
        // what is on that line is only looked for, and no task is spoken from there
        rule.onAllNodesWithContentDescription("Speak tasks").assertCountEquals(0)
        noteLine.performTextInput(phrase)
        until { model.uiState.value.reading?.text == phrase }
        rule.onAllNodesWithContentDescription("Add task").assertCountEquals(0)
        noteLine.performImeAction()
        rule.waitForIdle()
        assertEquals(3, s.notes.notes.value.size)
        assertEquals(1, s.tasks.tasks.value.count { it.title == "Call Ada" })
        shot("saved-note")
    }

    @Test fun onTheNotesTheLineFindsAndAButtonMakesOne() {
        val s = PoolSample()
        show(s)
        swipe(right = false)
        shows("3 notes")
        // a word far down in the text
        noteLine.performTextInput("appendix")
        until { rule.onAllNodesWithText("The plumber's number is on the boiler itself.").fetchSemanticsNodes().isEmpty() }
        rule.onNodeWithText("The tables go in the appendix.").assertIsDisplayed()
        rule.onAllNodesWithText("Tomorrow").assertCountEquals(0) // a note has no day to propose
        shot("18-notes-finding")
        rule.onNodeWithContentDescription("Clear").performClick()
        shows("3 notes")
        rule.onNodeWithContentDescription("New note").performClick()
        until { notes.isNotEmpty() }
        assertEquals("", s.notes.notes.value.first { it.id == notes.single() }.body)
        shot("18-notes-new")
        // back on the tasks, it writes tasks
        swipe(right = true)
        line.assertIsDisplayed()
    }

    @Test fun pulledDownForLongTheListLeavesOnlyWhatCannotWait() {
        show(PoolSample())
        fun pull(by: Dp) = rule.onNodeWithText("Finish chapter 3").performTouchInput { down(center); repeat(10) { moveBy(Offset(0f, by.toPx() / 10)) } }
        pull(120.dp)
        rule.waitForIdle()
        shot("10-pull")
        rule.onNodeWithText("Finish chapter 3").performTouchInput { up() }
        rule.waitForIdle()
        assertEquals(0, focused) // short of it, nothing
        pull(230.dp)
        rule.waitForIdle()
        assertEquals(1, focused)
        rule.onNodeWithText("Finish chapter 3").performTouchInput { up() }
        rule.waitForIdle()
    }

    @Test fun aLineSaysWhatItWillBeAndEnterAddsIt() {
        val s = PoolSample()
        show(s)
        write("Buy candles tomorrow at 18 !! #charity-dinner")
        rule.onNodeWithText("#Charity-dinner · Rotaract, with Luca and Marta", substring = true).assertIsDisplayed()
        shot("5-writing")
        rule.addFromLine()
        until { s.tasks.tasks.value.any { it.title == "Buy candles" } }
        until { rule.onAllNodesWithText("Buy candles").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(s.dinner.id, s.task("Buy candles").projectId)
    }

    @Test fun whatIsLookedForAmongTheTasksIsFoundInTheNotesTooAndBack() {
        show(PoolSample())
        write("boiler")
        until { rule.onAllNodesWithText("Look at 1 note").fetchSemanticsNodes().isNotEmpty() }
        shot("32-look-at-notes")
        rule.onNodeWithText("Look at 1 note").performClick()
        until { rule.onAllNodesWithText("Look at 1 task").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("The plumber's number is on the boiler itself.").assertIsDisplayed()
        shot("33-look-at-tasks")
        rule.onNodeWithText("Look at 1 task").performClick()
        until { rule.onAllNodesWithText("Look at 1 note").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Call the plumber about the boiler").assertIsDisplayed()
    }

    @Test fun theLineOpensTheSheetWithItsWordsAndAllATaskCanHave() {
        val s = PoolSample()
        show(s)
        write("Send the draft")
        // the line only finds, until one asks for a task: Enter is a search, which puts the keyboard away with the words still there
        line.assert(hasImeAction(ImeAction.Search)).performImeAction()
        rule.waitForIdle()
        line.assertIsNotFocused()
        assertEquals("Send the draft", model.draft.line.text)
        rule.onAllNodesWithContentDescription("Date: none").assertCountEquals(0)
        rule.onNodeWithContentDescription("Make it a task").performClick()
        rule.waitForIdle()
        fun tap(chip: String) {
            rule.onNodeWithContentDescription("All a task can have").performScrollToNode(hasContentDescription(chip))
            rule.onNodeWithContentDescription(chip).performClick(); rule.waitForIdle()
        }
        fun choose(label: String) { rule.onAllNodesWithText(label).onLast().performClick(); rule.waitForIdle() }
        tap("Date: none")
        choose("Tomorrow")
        rule.onNodeWithContentDescription("Date: Tomorrow").assertExists()
        tap("Priority: none")
        choose("!! High")
        tap("Duration: none")
        choose("1 h")
        shot("40-task-chips")
        // taken away again, from the same place
        tap("Priority: !! High")
        choose("None")
        assertEquals("Send the draft tomorrow ~1h", model.draft.line.text)
        rule.onNodeWithContentDescription("Add task").performClick()
        until { s.tasks.tasks.value.any { it.title == "Send the draft" } }
        val t = s.task("Send the draft")
        assertEquals(listOf(s.today.plusDays(1), 60L, 4), listOf(t.day, t.duration?.toMinutes(), t.prio))
        // it stays for another, and what is left there is on the line
        rule.onNodeWithContentDescription("The new task").performTextInput("Another")
        rule.onNodeWithContentDescription("Close the new task").performClick()
        until { rule.onAllNodesWithContentDescription("Make it a task").fetchSemanticsNodes().isNotEmpty() }
        assertEquals("Another", model.draft.line.text)
        rule.onNodeWithContentDescription("Clear").performClick()
        rule.waitForIdle()
        // the + opens it empty, in the space one is in or the one picked there
        rule.onNodeWithContentDescription("New task").performClick()
        rule.onNodeWithContentDescription("The new task").performTextInput("Buy balloons")
        until { model.uiState.value.reading?.text == "Buy balloons" }
        rule.onNodeWithContentDescription("Goes in", substring = true).performClick()
        rule.onAllNodesWithText("Rotaract").onLast().performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Add task").performClick()
        until { s.tasks.tasks.value.any { it.title == "Buy balloons" } }
        assertEquals(s.club.id, s.task("Buy balloons").space)
    }

    private val newTask get() = rule.onNodeWithContentDescription("The new task")
    private fun noNode(description: String) = rule.onAllNodesWithContentDescription(description).assertCountEquals(0)

    /** A phone that hears, and lets Pallino. */
    private fun hears() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        val service = ComponentName("com.example.speech", "Recognition")
        shadowOf(app.packageManager).run {
            addServiceIfNotPresent(service)
            addIntentFilterForService(service, IntentFilter(RecognitionService.SERVICE_INTERFACE))
        }
    }

    private fun heard(words: String, last: Boolean = false) {
        rule.runOnUiThread {
            val said = Bundle().apply { putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, arrayListOf(words)) }
            shadowOf(ShadowSpeechRecognizer.getLatestSpeechRecognizer()).run { if (last) triggerOnResults(said) else triggerOnPartialResults(said) }
        }
        rule.waitForIdle()
    }

    @Test fun speakingTakesThePlaceOfTheWordsOfANewTask() {
        hears()
        val s = PoolSample()
        show(s)
        // the line goes to the end: the voice is where tasks are made
        noNode("Speak tasks")
        val room = rule.onNode(isRoot()).fetchSemanticsNode().boundsInRoot.width
        assertTrue(line.fetchSemanticsNode().boundsInRoot.right > room - with(rule.density) { 40.dp.toPx() })
        shot("41-line-to-the-end")
        rule.onNodeWithContentDescription("New task").performClick()
        rule.onNodeWithContentDescription("Speak tasks").assertIsDisplayed()
        shot("42-new-task")
        // a task being written has the arrow there
        newTask.performTextInput("Buy")
        rule.waitForIdle()
        noNode("Speak tasks")
        rule.onNodeWithContentDescription("Add task").assertIsDisplayed()
        newTask.performTextReplacement("")
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Speak tasks").performClick()
        rule.waitForIdle()
        noNode("The new task")
        rule.onNodeWithText("Listening").assertIsDisplayed()
        shot("43-listening")
        heard("Water the plants tomorrow, then call Anna")
        rule.onNodeWithText("Water the plants tomorrow, then call Anna").assertIsDisplayed()
        // a tap outside loses nothing of it
        noNode("Close the new task")
        rule.onNode(isRoot()).performTouchInput { click(Offset(width / 2f, height * 0.2f)) }
        rule.waitForIdle()
        rule.onNodeWithText("Listening").assertIsDisplayed()
        shot("44-heard")
        rule.onNodeWithContentDescription("Done speaking").performClick()
        heard("Water the plants tomorrow, then call Anna, then fix the intro project thesis urgent", last = true)
        until { model.spoken.value?.reading == false }
        rule.waitForIdle()
        rule.onNodeWithText("3 tasks").assertIsDisplayed()
        shot("45-spoken")
        rule.onNodeWithContentDescription("Leave out Call Anna").performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Add 2 tasks").performClick()
        until { s.tasks.tasks.value.any { it.title == "Fix the intro" } }
        rule.waitForIdle()
        assertEquals(1, s.task("Fix the intro").prio)
        // all of it is added: the list is there again
        noNode("Close what was said")
        noNode("The new task")
        line.assertIsDisplayed()
        shot("46-added")
    }

    @Test fun leavingTheVoiceGivesTheWordsTheirPlaceBack() {
        hears()
        val s = PoolSample()
        show(s)
        val before = s.tasks.tasks.value.size
        rule.onNodeWithContentDescription("New task").performClick()
        rule.onNodeWithContentDescription("Speak tasks").performClick()
        heard("Water the plants")
        back()
        newTask.assertIsFocused()
        // from what was found too, and nothing of it is kept
        rule.onNodeWithContentDescription("Speak tasks").performClick()
        rule.waitForIdle()
        rule.onAllNodesWithText("Water the plants").assertCountEquals(0)
        rule.onNodeWithContentDescription("Done speaking").performClick()
        heard("Call Anna", last = true)
        until { model.spoken.value?.reading == false }
        rule.onNodeWithContentDescription("Close what was said").performClick()
        rule.waitForIdle()
        newTask.assertIsFocused()
        assertEquals(null, model.spoken.value)
        // with nothing said yet, a tap outside closes all of it
        rule.onNodeWithContentDescription("Speak tasks").performClick()
        rule.onNodeWithContentDescription("Close the new task").performClick()
        rule.waitForIdle()
        noNode("The new task")
        rule.onAllNodesWithText("Listening").assertCountEquals(0)
        assertEquals(before, s.tasks.tasks.value.size)
    }

    @Test fun howeverMuchIsSaidTheArrowStaysInSight() {
        show(PoolSample(), fontScale = 1.5f)
        rule.onNodeWithContentDescription("New task").performClick()
        model.onAction(PoolAction.Said((1..15).joinToString(". ") { "Water plant number $it tomorrow" }))
        until { model.spoken.value?.reading == false }
        rule.waitForIdle()
        shot("47-much-spoken")
        rule.onNodeWithText("15 tasks").assertIsDisplayed()
        rule.onNodeWithContentDescription("Add 15 tasks").assertIsDisplayed()
        rule.onNodeWithText("Water plant number 15").performScrollTo().assertIsDisplayed()
        shot("47-much-spoken")
    }

    @Test fun whatIsSaidGoesToTheSpaceChosenOnTheSheet() {
        hears()
        val s = PoolSample()
        show(s)
        rule.onNodeWithContentDescription("New task").performClick()
        rule.onNodeWithContentDescription("Goes in", substring = true).performClick()
        rule.onAllNodesWithText("Rotaract").onLast().performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Speak tasks").performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Done speaking").performClick()
        heard("Buy balloons", last = true)
        until { model.spoken.value?.reading == false }
        rule.onNodeWithContentDescription("Add the task").performClick()
        until { s.tasks.tasks.value.any { it.title == "Buy balloons" } }
        assertEquals(s.club.id, s.task("Buy balloons").space)
        // only that time: the next goes where its words say
        assertEquals(null, model.uiState.value.picked)
    }

    @Test fun whatIsWrittenIsLookedForToo() {
        show(PoolSample())
        write("boiler")
        until { model.uiState.value.reading?.finding?.tasks?.isNotEmpty() == true }
        until { rule.onAllNodesWithText("Look at 1 note").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Call the plumber about the boiler").assertIsDisplayed()
        shot("6-finding")
        rule.onNodeWithContentDescription("Clear").performClick()
        until { model.uiState.value.reading == null }
        rule.onNodeWithText("Overdue").assertIsDisplayed()
    }

    @Test fun aLinkedTaskOpensItsNoteFromTheList() {
        val s = PoolSample()
        val title = "Call the plumber about the boiler"
        val id = NoteId("n3")
        s.tasks.tasks.value = s.tasks.tasks.value.map { if (it.title == title) it.copy(noteId = id) else it }
        show(s)
        rule.onNodeWithText(title).performClick()
        until { model.uiState.value.opened != null }
        rule.onNodeWithText("Open note").performScrollTo().performClick()
        assertEquals(listOf(id), notes)
        until { model.uiState.value.opened == null }
    }

    @Test fun aTaskOpensOverTheListAndItsDayIsATap() {
        val s = PoolSample()
        show(s)
        rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange) and hasScrollToNodeAction() and hasAnyDescendant(hasText("Overdue"))).performScrollToNode(hasText("Send the invitations"))
        rule.onNodeWithText("Send the invitations").performClick()
        until { model.uiState.value.opened != null }
        rule.waitForIdle()
        shot("7-task")
        rule.onNodeWithContentDescription("Saturday").performClick()
        until { s.task("Send the invitations").day == s.today.plusDays(3) }
        // its space isn't a tap away: that is in Details
        rule.onAllNodesWithContentDescription("Rotaract, chosen").assertCountEquals(0)
        rule.onNode(hasContentDescriptionExactly("!!! Urgent")).performScrollTo().performClick()
        until { s.task("Send the invitations").prio == 1 }
        rule.onNodeWithText("Details").performClick()
        assertEquals(listOf(s.task("Send the invitations").id), tasks)
    }

    @Test fun aTaskWithSubtasksOpenAsksBeforeItIsDone() {
        val s = PoolSample()
        show(s)
        rule.onNodeWithContentDescription("Done: Finish chapter 3").performClick()
        rule.waitForIdle()
        assertTrue(!s.task("Finish chapter 3").done)
        rule.onNodeWithContentDescription("Done: Call the plumber about the boiler").performClick()
        until { s.task("Call the plumber about the boiler").done }
    }

    @Test fun theListIsNarrowedFromTheSheetOfFiltersWhichKeepsTheOnesOneNames() {
        val s = PoolSample()
        show(s)
        rule.onNodeWithContentDescription("Filters").performClick()
        rule.onNodeWithText("With a deadline").assertIsDisplayed()
        rule.onNodeWithText("Next 7 days").performClick()
        rule.onNodeWithText("Marta").performClick()
        until { model.uiState.value.sections.isEmpty() }
        rule.onNodeWithText("Show 0 tasks").assertIsDisplayed()
        // what is on, tapped, is off
        rule.onNodeWithContentDescription("Marta, chosen").performClick()
        rule.onNodeWithText("Luca").performClick()
        until { model.uiState.value.sections.singleOrNull()?.tasks?.singleOrNull()?.title == "Book the hall" }
        shot("23-filters")
        rule.onNodeWithText("Keep this filter").performClick()
        rule.onNodeWithContentDescription("The filter's name").assertTextEquals("Next 7 days · Luca")
        rule.onNodeWithContentDescription("The filter's name").performTextReplacement("Luca's week")
        shot("23-filters-name")
        rule.onNodeWithText("Keep").performClick()
        until { model.uiState.value.savedFilters.singleOrNull()?.name == "Luca's week" }
        rule.onNodeWithContentDescription("Filter Luca's week").assertIsSelected()
        rule.onNodeWithText("Keep this filter").assertDoesNotExist()
        shot("23-filters-kept")
        rule.onNodeWithText("Show 1 task").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Finish chapter 3").assertDoesNotExist()
        rule.onNodeWithText("1 task, filtered").assertIsDisplayed()
        shot("23-filtered")
        // tapped again it is off, held it can go
        rule.onNodeWithContentDescription("Filters").performClick()
        rule.onNodeWithContentDescription("Filter Luca's week").performClick()
        until { !model.uiState.value.filters.any }
        rule.onNodeWithContentDescription("Filter Luca's week").performTouchInput { longClick() }
        rule.onNodeWithText("Delete").performClick()
        until { model.uiState.value.savedFilters.isEmpty() }
    }

    @Test fun withNoTaskThereIsAPictureAndNothingSuggested() {
        show(PoolSample(empty = true))
        rule.onNodeWithContentDescription("Nothing to do").assertIsDisplayed()
        rule.onNodeWithText("Buy milk #groceries").assertDoesNotExist()
        shot("8-first")
    }

    @Test fun withLargeTextNothingIsLost() {
        show(PoolSample(), fontScale = 1.8f)
        rule.onNodeWithText("Finish chapter 3").assertIsDisplayed()
        shot("9-large")
    }
}
