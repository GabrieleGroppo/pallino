package me.pallino.ui.pool

import me.pallino.logic.pool.PoolPlace
import me.pallino.data.ProjectId
import me.pallino.data.Project
import me.pallino.ui.theme.Appearance
import me.pallino.data.ThemeMode
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.Color
import me.pallino.data.Recurrence
import me.pallino.data.Reminder
import me.pallino.data.RepeatUnit
import me.pallino.data.ai.AiEngine
import me.pallino.data.ai.AiExtraction
import me.pallino.data.ai.AiProvider
import me.pallino.data.ai.AiTask
import me.pallino.data.ai.TaskExtractionRequest
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.exp
import kotlin.math.sin
import android.Manifest
import android.app.Application
import android.content.ComponentName
import android.content.IntentFilter
import android.graphics.Bitmap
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
            val canvas = android.graphics.Canvas(image)
            WindowInspector.getGlobalWindowViews().forEachIndexed { i, root ->
                if (i > 0) canvas.drawColor(0x52000000)
                root.draw(canvas)
            }
            File(dir, "$name.png").also { it.parentFile?.mkdirs() }.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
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

    private val speak get() = rule.onNodeWithContentDescription("Speak with Rambler")

    /** An AI that knows this one speech, as far as it was said. */
    private val knowing = object : AiProvider {
        override suspend fun extractTasks(engine: AiEngine, request: TaskExtractionRequest): AiExtraction {
            val said = request.text
            val today = LocalDate.of(2026, 12, 23)
            return AiExtraction.Success(listOf(
                AiTask("Send chapter 3 to the advisor", evidence = "tomorrow at 9 I have to send chapter 3 to the advisor very urgent", day = today.plusDays(1), time = LocalTime.of(9, 0), priority = 1, reminders = listOf(Reminder.Before(30)), space = 1, project = "Thesis"),
                AiTask("Pay the gas bill", evidence = "pay the gas bill by Friday", deadline = today.plusDays(2), space = 0, project = "house"),
                AiTask("Ask the restaurant for the menu", description = "With a choice for who doesn’t eat meat", evidence = "Marta should ask the restaurant for the menu with something vegetarian", assignee = "Marta", space = 2, project = "Charity dinner"),
                AiTask("Go to the gym", evidence = "go to the gym every Monday at 7", day = today.plusDays(5), time = LocalTime.of(19, 0), recurrence = Recurrence(RepeatUnit.Week), space = 0),
            ).filter { it.evidence in said })
        }
    }

    private val speech = listOf("tomorrow at 9 I have to send chapter 3 to the advisor very urgent", "then pay the gas bill by Friday", "Marta should ask the restaurant for the menu with something vegetarian", "and go to the gym every Monday at 7")

    @Test fun theTasksComeAsCardsWhileOneSpeaks() {
        hears()
        val s = PoolSample(ai = knowing)
        show(s)
        // the line goes to the end: the voice is where tasks are made
        noNode("Speak with Rambler")
        val room = rule.onNode(isRoot()).fetchSemanticsNode().boundsInRoot
        assertTrue(line.fetchSemanticsNode().boundsInRoot.right > room.width - with(rule.density) { 40.dp.toPx() })
        shot("41-line-to-the-end")
        rule.onNodeWithContentDescription("New task").performClick()
        speak.assertIsDisplayed()
        shot("42-new-task")
        // a task being written has the arrow there
        newTask.performTextInput("Buy")
        rule.waitForIdle()
        noNode("Speak with Rambler")
        rule.onNodeWithContentDescription("Add task").assertIsDisplayed()
        newTask.performTextReplacement("")
        rule.waitForIdle()
        speak.performClick()
        rule.waitForIdle()
        // it has the whole screen
        noNode("The new task")
        rule.onNodeWithText("Listening").assertIsDisplayed()
        assertTrue(view.keepScreenOn)
        shot("43-listening")
        heard("tomorrow at 9 I have to send")
        rule.onNodeWithText("tomorrow at 9 I have to send").assertIsDisplayed()
        shot("44-heard")
        // a pause, and what was said is there as a task: the words after it are under it
        heard(speech.take(2).joinToString(" "))
        until { model.spoken.value?.cards?.size == 2 }
        heard(speech.take(3).joinToString(" "))
        rule.onNodeWithText("Listening · 2 tasks").assertIsDisplayed()
        rule.onNodeWithText("Send chapter 3 to the advisor").assertIsDisplayed()
        rule.onNodeWithText(speech[2]).assertIsDisplayed()
        shot("45-first-cards")
        rule.onNodeWithText("Done").performClick()
        heard(speech.joinToString(" "), last = true)
        until { model.spoken.value?.run { !reading && cards.size == 4 } == true }
        rule.waitForIdle()
        rule.onNodeWithText("4 tasks to add").assertIsDisplayed()
        assertTrue(!view.keepScreenOn)
        rule.onAllNodesWithText("Listening").assertCountEquals(0)
        shot("46-cards")
        rule.onNodeWithText("#Charity-dinner").assertIsDisplayed()
        rule.onNodeWithText("by Fri 25 Dec").assertIsDisplayed()
        rule.onNodeWithContentDescription("Leave out Pay the gas bill").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Add 3 tasks").performClick()
        until { s.tasks.tasks.value.any { it.title == "Go to the gym" } }
        rule.waitForIdle()
        assertEquals(listOf(s.uni.id, s.thesis.id, 1), s.task("Send chapter 3 to the advisor").run { listOf(space, projectId, prio) })
        assertEquals(listOf(s.club.id, "Marta"), s.task("Ask the restaurant for the menu").run { listOf(space, who) })
        assertTrue(s.tasks.tasks.value.none { it.title == "Pay the gas bill" })
        // all of it is added: the list is there again
        noNode("Close Rambler")
        noNode("The new task")
        line.assertIsDisplayed()
        shot("48-added")
    }

    @Test fun aCardsSpaceIsATapToCorrect() {
        val s = PoolSample(ai = knowing)
        show(s)
        model.onAction(PoolAction.Said(speech.joinToString(" ")))
        until { model.spoken.value?.reading == false }
        rule.waitForIdle()
        rule.onAllNodesWithContentDescription("Goes in Personal").onFirst().performClick()
        rule.waitForIdle()
        rule.onAllNodes(isSelectable()).assertCountEquals(3)
        shot("47-another-space")
        rule.onNode(hasText("Rotaract") and isSelectable()).performClick()
        until { model.spoken.value!!.cards[1].target.space == s.club }
        rule.waitForIdle()
        rule.onAllNodesWithContentDescription("Goes in Rotaract").assertCountEquals(2)
        rule.onNodeWithText("Add 4 tasks").performClick()
        until { s.tasks.tasks.value.any { it.title == "Pay the gas bill" } }
        assertEquals(s.club.id, s.task("Pay the gas bill").space)
    }

    @Test fun twoProjectsOfOneNameAreToldApartByTheirSpace() {
        val s = PoolSample(ai = object : AiProvider {
            override suspend fun extractTasks(engine: AiEngine, request: TaskExtractionRequest) = AiExtraction.Success(listOf(
                AiTask("Book the aula magna", evidence = "book the aula magna", space = 1, project = "Events"), AiTask("Call the sponsors", evidence = "call the sponsors", space = 2, project = "Events"),
            ))
        })
        s.projects.projects.value += listOf(Project(ProjectId("uni-events"), s.uni.id, "Events"), Project(ProjectId("club-events"), s.club.id, "Events"))
        show(s)
        model.onAction(PoolAction.Said("book the aula magna and call the sponsors"))
        until { model.spoken.value?.reading == false }
        rule.waitForIdle()
        rule.onAllNodesWithText("#Events").assertCountEquals(2)
        rule.onNodeWithContentDescription("Goes in University").assertIsDisplayed()
        rule.onNodeWithContentDescription("Goes in Rotaract").assertIsDisplayed()
        shot("56-one-name")
        rule.onNodeWithText("Add 2 tasks").performClick()
        until { s.tasks.tasks.value.any { it.title == "Call the sponsors" } }
        assertEquals(listOf("uni-events", "club-events"), listOf("Book the aula magna", "Call the sponsors").map { s.task(it).projectId?.value })
        model.onAction(PoolAction.Went(PoolPlace(tag = "events")))
        rule.waitForIdle()
        shot("57-one-name-list")
    }

    private val spokenTask get() = rule.onNodeWithContentDescription("The spoken task")

    @Test fun aCardIsATapToChange() {
        hears()
        val s = PoolSample(ai = knowing)
        show(s)
        rule.onNodeWithContentDescription("New task").performClick()
        speak.performClick()
        heard(speech.joinToString(" "))
        until { model.spoken.value?.cards?.size == 4 }
        // while one speaks: it is over, to write
        rule.onNodeWithText("Ask the restaurant for the menu").performClick()
        heard(speech.joinToString(" "), last = true)
        until { model.spoken.value?.reading == false }
        rule.waitForIdle()
        spokenTask.assertIsDisplayed().assertIsNotFocused()
        assertEquals("Ask the restaurant for the menu #Charity-dinner @Marta", model.draft.card!!.line.text)
        // what is under it isn't there to be tapped, or read aloud
        rule.onAllNodesWithText("Go to the gym").assertCountEquals(0)
        shot("52-change")
        // one word of it, with what it can have on the chips
        spokenTask.performTextReplacement("Ask the bistro for the menu #Charity-dinner @Marta")
        rule.onNodeWithContentDescription("Date: none").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Tomorrow").performClick()
        rule.onNodeWithContentDescription("Its description").performTextReplacement("Something with no meat")
        rule.waitForIdle()
        shot("53-changed")
        rule.onNodeWithContentDescription("Done").performClick()
        rule.waitForIdle()
        noNode("The spoken task")
        rule.onNodeWithText("Ask the bistro for the menu").assertIsDisplayed()
        rule.onNodeWithText("Something with no meat").assertIsDisplayed()
        shot("54-cards-changed")
        // Back keeps it too, and only closes it
        rule.onNodeWithText("Pay the gas bill").performClick()
        rule.waitForIdle()
        // the projects are those of its space, or none
        rule.onNodeWithContentDescription("Project: #house").performClick()
        rule.waitForIdle()
        rule.onAllNodes(isSelectable()).assertCountEquals(3)
        rule.onNodeWithText("#books").performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Goes in Personal").performClick()
        rule.waitForIdle()
        rule.onNode(hasText("University") and isSelectable()).performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Goes in University").assertIsDisplayed()
        spokenTask.performTextReplacement("Pay the gas by friday")
        back()
        rule.waitForIdle()
        noNode("The spoken task")
        rule.onNodeWithText("Add 4 tasks").performClick()
        until { s.tasks.tasks.value.any { it.title == "Go to the gym" } }
        assertEquals(listOf(s.club.id, s.dinner.id, "Marta", s.today.plusDays(1), "Something with no meat"), s.task("Ask the bistro for the menu").run { listOf(space, projectId, who, day, desc) })
        assertEquals(listOf(s.uni.id, null, s.today.plusDays(2)), s.task("Pay the gas").run { listOf(space, projectId, deadline) })
    }

    @Test @Config(sdk = [35], qualifiers = "w640dp-h360dp-land-420dpi") fun aLongTaskIsChangedWhereThereIsLittleRoomToo() {
        show(PoolSample(ai = object : AiProvider {
            override suspend fun extractTasks(engine: AiEngine, request: TaskExtractionRequest) = AiExtraction.Success(listOf(AiTask("Prepare all there is to say to the advisor about the third chapter ".repeat(2).trim(), description = "The figures are to be made again, and the tables go in the appendix. ".repeat(6).trim(), evidence = "prepare", space = 1)))
        }), fontScale = 1.5f)
        model.onAction(PoolAction.Said("prepare"))
        until { model.spoken.value?.reading == false }
        rule.waitForIdle()
        rule.onNodeWithText("Prepare all", substring = true).performClick()
        rule.waitForIdle()
        shot("55-change-little-room")
        rule.onNodeWithContentDescription("Date: none").assertIsDisplayed()
        rule.onNodeWithContentDescription("Done").assertIsDisplayed().performClick()
        rule.waitForIdle()
        noNode("The spoken task")
    }

    @Test fun theCardsStandOutInTheDarkToo() {
        hears()
        Appearance.theme = ThemeMode.Dark
        try {
            show(PoolSample(ai = knowing))
            rule.onNodeWithContentDescription("New task").performClick()
            speak.performClick()
            heard(speech.joinToString(" "))
            until { model.spoken.value?.cards?.size == 4 }
            shot("46-cards-dark")
            rule.onNodeWithText("Go to the gym").assertIsDisplayed()
            rule.onNodeWithText("Send chapter 3 to the advisor").performClick()
            rule.waitForIdle()
            shot("52-change-dark")
        } finally { Appearance.theme = ThemeMode.System }
    }

    @Test @Config(sdk = [35], qualifiers = "w915dp-h412dp-land-420dpi") fun onAPhoneOnItsSideThereIsRoomForACard() {
        hears()
        show(PoolSample(ai = knowing))
        rule.onNodeWithContentDescription("New task").performClick()
        speak.performClick()
        heard(speech.joinToString(" "))
        until { model.spoken.value?.cards?.size == 4 }
        rule.waitForIdle()
        shot("51-on-its-side")
        rule.onNodeWithText("Go to the gym").assertIsDisplayed()
        rule.onNodeWithText("Done").assertIsDisplayed()
    }

    @Test fun leavingTheVoiceGivesTheWordsTheirPlaceBack() {
        hears()
        val s = PoolSample()
        show(s)
        val before = s.tasks.tasks.value.size
        rule.onNodeWithContentDescription("New task").performClick()
        speak.performClick()
        rule.waitForIdle()
        // nothing said yet: Back is to leave it
        back()
        newTask.assertIsFocused()
        speak.performClick()
        heard("Water the plants")
        rule.onNodeWithContentDescription("Close Rambler").performClick()
        rule.waitForIdle()
        newTask.assertIsFocused()
        // nothing of it is kept
        speak.performClick()
        rule.waitForIdle()
        rule.onAllNodesWithText("Water the plants").assertCountEquals(0)
        heard("Call")
        // with something said, Back ends it and is not yet to leave it
        back()
        heard("Call Anna", last = true)
        rule.onNodeWithText("1 task to add").assertIsDisplayed()
        rule.onNodeWithContentDescription("Close Rambler").performClick()
        rule.waitForIdle()
        newTask.assertIsFocused()
        assertEquals(null, model.spoken.value)
        rule.onNodeWithContentDescription("Close the new task").performClick()
        rule.waitForIdle()
        noNode("The new task")
        assertEquals(before, s.tasks.tasks.value.size)
    }

    @Test fun howeverMuchIsSaidTheButtonStaysInSight() {
        hears()
        show(PoolSample(), fontScale = 1.5f)
        rule.onNodeWithContentDescription("New task").performClick()
        speak.performClick()
        val said = (1..15).joinToString(". ") { "Water plant number $it tomorrow" }
        heard(said)
        until { model.spoken.value?.cards?.size == 15 }
        heard("$said. Then call Anna about the week by the sea, and ask her who else is coming with us")
        // the last is always in sight, with the words after it
        rule.onNodeWithText("who else is coming with us", substring = true).assertIsDisplayed()
        shot("49-much-spoken-listening")
        rule.onNodeWithText("Done").performClick()
        heard(said, last = true)
        until { model.spoken.value?.reading == false }
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Water plant number 1"))
        rule.waitForIdle()
        shot("49-much-spoken")
        rule.onNodeWithText("Add 15 tasks").assertIsDisplayed()
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Water plant number 15"))
        rule.onNodeWithText("Water plant number 15").assertIsDisplayed()
        shot("49-much-spoken-end")
    }

    @Test fun withNoTaskInItItIsSaid() {
        hears()
        show(PoolSample(ai = knowing))
        rule.onNodeWithContentDescription("New task").performClick()
        speak.performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Done").performClick()
        heard("ehm so", last = true)
        until { model.spoken.value?.reading == false }
        rule.waitForIdle()
        rule.onNodeWithText("No task in there").assertIsDisplayed()
        rule.onNodeWithText("Say more").assertIsDisplayed()
        shot("50-no-task")
    }

    @Test fun whatIsSaidGoesToTheSpaceChosenOnTheSheet() {
        hears()
        val s = PoolSample()
        show(s)
        rule.onNodeWithContentDescription("New task").performClick()
        rule.onNodeWithContentDescription("Goes in", substring = true).performClick()
        rule.onAllNodesWithText("Rotaract").onLast().performClick()
        rule.waitForIdle()
        speak.performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Done").performClick()
        heard("Buy balloons", last = true)
        until { model.spoken.value?.reading == false }
        rule.onNodeWithText("Add 1 task").performClick()
        until { s.tasks.tasks.value.any { it.title == "Buy balloons" } }
        assertEquals(s.club.id, s.task("Buy balloons").space)
        // only that time: the next goes where its words say
        assertEquals(null, model.uiState.value.picked)
    }

    /** The dots moment by moment, as nothing else can show how they move. */
    @Test fun theDotsOfAVoice() {
        val time = mutableFloatStateOf(0f)
        val loud = mutableFloatStateOf(0f)
        rule.setContent { view = LocalView.current; Canvas(Modifier.size(340.dp, 170.dp)) { voiceDots(Color(0xFF3A2E22), time.floatValue, loud.floatValue) } }
        val frames = if (System.getenv("PALLINO_SHOTS_DOTS") != null) 180 else 2
        repeat(frames) { i ->
            val t = i / 30f
            time.floatValue += 1 / 30f * (1f + 1.2f * loud.floatValue)
            val to = if (t < 1) 0f else (0.55f + 0.45f * sin(t * 7f)) * (if ((t * 0.9f).toInt() % 3 == 2) 0.1f else 1f)
            loud.floatValue += (to - loud.floatValue) * (1 - exp(-(1 / 30f) / if (to > loud.floatValue) 0.09f else 0.38f))
            shot("dots/%03d".format(i))
        }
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
