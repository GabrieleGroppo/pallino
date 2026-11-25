package com.gabriele.pallino.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.gabriele.pallino.data.SwipeAction
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Swipes on a task in a scrolling list: only a deliberate, sideways one runs its action. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h800dp")
class SwipeRowTest {
    @get:Rule val rule = createComposeRule()
    private val swiped = mutableListOf<SwipeAction>()
    private var opened = 0

    private fun list(right: SwipeAction = SwipeAction.Complete, left: SwipeAction = SwipeAction.Snooze) = rule.setContent {
        LazyColumn(Modifier.fillMaxSize()) {
            items(30) { i ->
                SwipeRow(right, left, Color.Red, onSwipe = { swiped += it }) {
                    Box(Modifier.fillMaxWidth().height(60.dp).testTag("task$i").clickable { opened++ }) { Text("Task $i") }
                }
            }
        }
    }

    private fun onTask(gesture: TouchInjectionScope.() -> Unit) {
        rule.onNodeWithTag("task3").performTouchInput(gesture)
        rule.waitForIdle()
    }

    /** A drag by [x] and [y] times the row's width, in [steps] moves 16 ms apart. */
    private fun drag(x: Float, y: Float, steps: Int = 20) = onTask {
        down(center)
        repeat(steps) { moveBy(Offset(width * x / steps, width * y / steps), delayMillis = 16) }
        up()
    }

    @Test
    fun aDeliberateSwipeRunsItsSidesAction() {
        list()
        drag(0.6f, 0f)
        drag(-0.6f, 0f)
        drag(0.6f, 0.15f) // a little slanted, as a thumb does
        assertEquals(listOf(SwipeAction.Complete, SwipeAction.Snooze, SwipeAction.Complete), swiped)
        assertEquals(0, opened)
    }

    @Test
    fun shortOrQuickOnesDoNothing() {
        list()
        drag(0.3f, 0f)
        drag(0.25f, 0f, steps = 3) // a flick: fast, but not far
        assertEquals(emptyList<SwipeAction>(), swiped)
    }

    @Test
    fun aDiagonalDragScrollsTheList() {
        list()
        drag(0.5f, -0.5f)
        assertEquals(emptyList<SwipeAction>(), swiped)
    }

    @Test
    fun scrollingTheListDoesNothing() {
        list()
        drag(0.1f, -1.2f)
        assertEquals(emptyList<SwipeAction>(), swiped)
    }

    @Test
    fun goingBackBeforeLettingGoDoesNothing() {
        list()
        onTask {
            down(center)
            repeat(20) { moveBy(Offset(width * 0.03f, 0f), delayMillis = 16) }
            repeat(20) { moveBy(Offset(-width * 0.02f, 0f), delayMillis = 16) }
            up()
        }
        assertEquals(emptyList<SwipeAction>(), swiped)
    }

    @Test
    fun aSideThatIsOffDoesntMove() {
        list(right = SwipeAction.Off)
        drag(0.7f, 0f)
        assertEquals(emptyList<SwipeAction>(), swiped)
    }

    @Test
    fun aTapStillOpensTheTask() {
        list()
        rule.onNodeWithTag("task3").performClick()
        rule.waitForIdle()
        assertEquals(1, opened)
        assertEquals(emptyList<SwipeAction>(), swiped)
    }

    @Test
    fun aSideThatIsOffCanStillBeInTheActionsMenu() {
        rule.setContent {
            SwipeRow(SwipeAction.Off, SwipeAction.Snooze, Color.Red, onSwipe = { swiped += it }, actions = listOf(SwipeAction.Complete, SwipeAction.Snooze)) {
                Box(Modifier.fillMaxWidth().height(60.dp).testTag("task3")) { Text("Task") }
            }
        }
        drag(0.6f, 0f)
        assertEquals(emptyList<SwipeAction>(), swiped)
        val actions = rule.onRoot().fetchSemanticsNode().let { root -> root.children + root }
            .firstNotNullOf { it.config.getOrNull(SemanticsActions.CustomActions) }
        assertEquals(listOf("Complete", "Snooze").map { SwipeAction.valueOf(it).label }, actions.map { it.label })
    }
}
