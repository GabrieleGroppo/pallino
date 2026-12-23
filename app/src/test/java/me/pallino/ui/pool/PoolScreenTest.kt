package me.pallino.ui.pool

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.inspector.WindowInspector
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescriptionExactly
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.Density
import androidx.lifecycle.ViewModelStore
import me.pallino.data.TaskId
import me.pallino.ui.LocalClock
import me.pallino.ui.LocalToday
import me.pallino.ui.Toaster
import me.pallino.ui.common.Messages
import me.pallino.ui.theme.PallinoTheme
import me.pallino.ui.workspace.PathTarget
import me.pallino.ui.workspace.WorkspaceSection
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
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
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
    private val went = mutableListOf<PathTarget>()
    private val tasks = mutableListOf<TaskId>()

    private fun show(s: PoolSample, fontScale: Float = 1f) {
        model = s.model(scope, Messages(scope)).also { models.put("pool", it) }
        rule.setContent {
            view = LocalView.current
            CompositionLocalProvider(LocalClock provides s.clock, LocalToday provides s.today, LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                PallinoTheme { PoolRoute(model, Toaster(), writeNow = false, onWriting = {}, onOpenTask = { tasks += it }, onGo = { went += it }) }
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

    private val line get() = rule.onNodeWithContentDescription("Write a task, or find one")
    private fun write(text: String) {
        line.performTextInput(text)
        until { model.uiState.value.reading?.text == text }
        rule.waitForIdle()
    }

    @Test fun everythingIsOneListByTimeAndATagFiltersIt() {
        show(PoolSample())
        rule.onNodeWithText("Overdue").assertIsDisplayed()
        rule.onNodeWithText("Finish chapter 3").assertIsDisplayed()
        rule.onAllNodesWithText("Check the figures").assertCountEquals(0) // under its task
        rule.onAllNodesWithText("Your tasks").assertCountEquals(0)
        shot("1-pool")
        val thesis = rule.onNodeWithContentDescription("#Thesis, ", substring = true)
        thesis.assertIsNotSelected().performClick()
        until { model.uiState.value.tag != null }
        // the same page, with less on it
        thesis.assertIsSelected()
        rule.onNodeWithText("Personal").assertIsDisplayed()
        rule.onAllNodesWithText("Overdue").assertCountEquals(0)
        shot("2-tag")
        thesis.performClick()
        until { model.uiState.value.place.isAll }
        rule.onNodeWithText("Overdue").assertIsDisplayed()
    }

    @Test fun aSpaceIsAPageOfItsOwnAndBackLeavesIt() {
        show(PoolSample())
        rule.onNodeWithText("Rotaract").performClick()
        until { model.uiState.value.space != null }
        rule.onNode(hasText("Rotaract") and isHeading()).assertIsDisplayed()
        rule.onAllNodesWithText("Finish chapter 3").assertCountEquals(0)
        shot("3-space")
        rule.onNodeWithContentDescription("Back").performClick()
        until { model.uiState.value.place.isAll }
        rule.onNodeWithText("Finish chapter 3").assertIsDisplayed()
    }

    @Test fun aFingerGoingRightShowsPallinoAndTheRest() {
        show(PoolSample())
        rule.onNode(isRoot()).performTouchInput { swipeRight(startX = width * 0.3f, endX = width * 0.95f, durationMillis = 250) }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Pallino, worried").assertIsDisplayed()
        rule.onNodeWithContentDescription("University, 1 of 3 done").assertIsDisplayed()
        shot("4-side")
        rule.onNodeWithText("Timeline").performClick()
        assertEquals(listOf<PathTarget>(PathTarget.Overview(WorkspaceSection.Timeline)), went)
        rule.onNodeWithContentDescription("Back to the tasks").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Overdue").assertIsDisplayed()
    }

    @Test fun aSpacesPageStaysWhereItIsUnderAFingerGoingRight() {
        show(PoolSample())
        rule.onNodeWithText("Rotaract").performClick()
        until { model.uiState.value.space != null }
        rule.onNode(isRoot()).performTouchInput { swipeRight(startX = width * 0.3f, endX = width * 0.95f, durationMillis = 250) }
        rule.onNode(hasText("Rotaract") and isHeading()).assertIsDisplayed()
    }

    @Test fun aLineSaysWhatItWillBeAndEnterAddsIt() {
        val s = PoolSample()
        show(s)
        write("Buy candles tomorrow at 18 !! #charity-dinner")
        rule.onNodeWithText("#Charity-dinner · Rotaract, with Luca and Marta", substring = true).assertIsDisplayed()
        shot("5-writing")
        line.performImeAction()
        until { s.tasks.tasks.value.any { it.title == "Buy candles" } }
        until { rule.onAllNodesWithText("Buy candles").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(s.dinner.id, s.task("Buy candles").projectId)
    }

    @Test fun whatIsWrittenIsLookedForToo() {
        show(PoolSample())
        write("boiler")
        until { model.uiState.value.reading?.finding?.tasks?.isNotEmpty() == true }
        rule.onAllNodesWithText("Boiler").assertCountEquals(0) // a note's: they are in Notes only
        rule.onNodeWithText("Call the plumber about the boiler").assertIsDisplayed()
        shot("6-finding")
        rule.onNodeWithContentDescription("Clear").performClick()
        until { model.uiState.value.reading == null }
        rule.onNodeWithText("Overdue").assertIsDisplayed()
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

    @Test fun aFirstTimeSaysHowToBegin() {
        show(PoolSample(empty = true))
        rule.onNodeWithText("Nothing to do yet").assertIsDisplayed()
        shot("8-first")
        rule.onNodeWithText("Buy milk #groceries").performClick()
        until { model.uiState.value.reading?.target != null }
        rule.onNodeWithText("#groceries (new)", substring = true, ignoreCase = true).assertIsDisplayed()
    }

    @Test fun withLargeTextNothingIsLost() {
        show(PoolSample(), fontScale = 1.8f)
        rule.onNodeWithText("Finish chapter 3").assertIsDisplayed()
        shot("9-large")
    }
}
