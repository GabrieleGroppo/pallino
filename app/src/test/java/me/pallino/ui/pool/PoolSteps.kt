package me.pallino.ui.pool

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe

/** The whole app is on the pool, where it opens. */
internal fun ComposeTestRule.onPool() = waitUntil(10_000) { onAllNodes(hasContentDescription(LINE) and hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }

/** From the pool to [page]: "Timeline", the page at its left; "Profile and settings", from the one at its right; "Notes", from there. */
internal fun ComposeTestRule.goFromPool(page: String) {
    onPool()
    if (page == "Timeline") {
        onNode(isRoot()).performTouchInput { swipe(Offset(width * 0.2f, height * 0.75f), Offset(width * 0.95f, height * 0.75f), 250) }
        waitUntil(10_000) { onAllNodesWithContentDescription("Back to the tasks").fetchSemanticsNodes().isNotEmpty() }
        return waitForIdle()
    }
    onNodeWithContentDescription("Profile").performClick()
    waitUntil(10_000) { onAllNodesWithText("Profile and settings").fetchSemanticsNodes().isNotEmpty() }
    waitForIdle() // the page has come all the way
    onNodeWithText("Profile and settings").performScrollTo().performClick()
    if (page != "Notes") return
    waitUntil(10_000) { onAllNodesWithText("Open notes").fetchSemanticsNodes().isNotEmpty() }
    waitForIdle()
    onNodeWithText("Open notes").performScrollTo().performClick()
}

/** The pool's line has the cursor, ready to write. */
internal fun ComposeTestRule.onPoolLine() {
    waitUntil(10_000) { onAllNodes(hasContentDescription(LINE) and hasSetTextAction() and isFocused()).fetchSemanticsNodes().isNotEmpty() }
    onNodeWithContentDescription(LINE).assertIsFocused()
}

private const val LINE = "Write a task, or find one"
