package me.pallino.ui.pool

import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo

/** The whole app is on the pool, where it opens. */
internal fun ComposeTestRule.onPool() = waitUntil(10_000) { onAllNodes(hasContentDescription(LINE) and hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }

/** From the pool to [page], by its name on the page beside the tasks: "Notes", "Timeline", "Profile and settings". */
internal fun ComposeTestRule.goFromPool(page: String) {
    onPool()
    onNodeWithContentDescription("Profile and more").performClick()
    waitUntil(10_000) { onAllNodesWithText(page).fetchSemanticsNodes().isNotEmpty() }
    waitForIdle() // the page has come all the way
    onNodeWithText(page).performScrollTo().performClick()
}

/** The pool's line has the cursor, ready to write. */
internal fun ComposeTestRule.onPoolLine() {
    waitUntil(10_000) { onAllNodes(hasContentDescription(LINE) and hasSetTextAction() and isFocused()).fetchSemanticsNodes().isNotEmpty() }
    onNodeWithContentDescription(LINE).assertIsFocused()
}

private const val LINE = "Write a task, or find one"
