package com.gabriele.pallino.ui.capture

import com.gabriele.pallino.ui.CaptureScreen
import com.gabriele.pallino.ui.Toaster
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.gabriele.pallino.data.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import com.gabriele.pallino.ui.notes.ListDraft
import com.gabriele.pallino.ui.spaces.SpaceDots
import com.gabriele.pallino.ui.spaces.spaceDotsPlace

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class SpaceDotsScreenTest {
    @get:Rule val rule = createComposeRule()
    private fun dots() = rule.onNode(hasContentDescription("Space:", substring = true))

    @Test fun theDotsAreTheSpacesWithoutAllSpacesAndKeepTheDraftWhenChangingSpace() {
        val data = TestData()
        val work = data.store.addSpace("Work", 0)
        val draft = CaptureState().apply { text = TextFieldValue("Keep this draft") }
        rule.setContent { CaptureScreen(data, draft, Toaster()) }
        rule.onNodeWithContentDescription("Space: Personal, 1 of 2. Tap or slide to change.").assertExists()
        dots().performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithContentDescription("Space: Work, 2 of 2. Tap or slide to change.").assertExists()
        assertEquals(work, data.store.space)
        assertEquals(work, data.store.overviewSpace)
        assertEquals("Keep this draft", draft.text.text)
        dots().performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(sid(0), data.store.space)
        rule.onAllNodes(hasContentDescription("All spaces", substring = true)).assertCountEquals(0)
    }

    @Test fun withLessRoomTheDotsStayInItAboveWhatIsUnderThem() {
        // as on Add with the keyboard up: the room ends above the middle of the screen (450dp)
        rule.setContent {
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxWidth().height(300.dp)) {
                    SpaceDots(3, 0, Color.Black, listOf("A", "B", "C"), {},
                        Modifier.align(Alignment.CenterEnd).spaceDotsPlace(bottom = 100.dp))
                }
            }
        }
        val there = dots().fetchSemanticsNode().boundsInRoot
        assertEquals(200f, there.bottom, 0.5f)
        assertEquals(84f, there.height, 0.5f)
    }

    @Test fun swipesOutsideTheDotsDoNotChangeSpace() {
        val data = TestData()
        data.store.addSpace("Work", 0)
        rule.setContent { CaptureScreen(data, CaptureState(), Toaster()) }
        rule.onRoot().performTouchInput {
            swipe(Offset(width * 0.2f, height * 0.7f), Offset(width * 0.2f, height * 0.35f), 500)
        }
        assertEquals(sid(0), data.store.space)
        rule.onRoot().performTouchInput {
            swipe(Offset(width * 0.2f, height * 0.35f), Offset(width * 0.2f, height * 0.7f), 500)
        }
        assertEquals(sid(0), data.store.space)
        rule.onRoot().performTouchInput {
            swipe(Offset(width * 0.15f, height * 0.4f), Offset(width * 0.8f, height * 0.4f), 500)
        }
        assertEquals(sid(0), data.store.space)
    }

    @Test fun onAddTheHandlesOfAListAreNotUnderTheDots() {
        val data = TestData()
        data.store.addSpace("Work", 0)
        val draft = CaptureState().apply {
            isNote = true
            isList = true
            list = ListDraft("- [ ] Milk\n- [ ] Bread")
        }
        rule.setContent { CaptureScreen(data, draft, Toaster()) }
        val there = dots().fetchSemanticsNode().boundsInRoot
        val handle = rule.onNodeWithContentDescription("Move Milk").fetchSemanticsNode().boundsInRoot
        assertTrue("handle $handle under the dots $there", handle.right <= there.left)
    }

    @Test fun theDotsAreAtTheMiddleOfTheScreenAndSlidingThemReachesTheFirstAndLastSpace() {
        val data = TestData()
        data.store.addSpace("Work", 0)
        val third = data.store.addSpace("Third", 1)
        rule.setContent { CaptureScreen(data, CaptureState(), Toaster()) }
        // not pushed down by Add's own room
        assertEquals(rule.onRoot().fetchSemanticsNode().boundsInRoot.center.y, dots().fetchSemanticsNode().boundsInRoot.center.y, 0.5f)
        dots().performTouchInput { swipe(start = center.copy(y = 4f), end = center.copy(y = height - 4f), durationMillis = 500) }
        assertEquals(third, data.store.space)
        dots().performTouchInput { swipe(start = center.copy(y = height - 4f), end = center.copy(y = 4f), durationMillis = 500) }
        assertEquals(sid(0), data.store.space)
        assertEquals(sid(0), data.store.overviewSpace)
    }
}
