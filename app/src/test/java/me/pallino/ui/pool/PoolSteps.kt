package me.pallino.ui.pool

import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick

/** The whole app is on the pool, where it opens. */
internal fun ComposeTestRule.onPool() =
    waitUntil(10_000) { onAllNodesWithContentDescription("Menu").fetchSemanticsNodes().isNotEmpty() && onAllNodesWithText("Your tasks").fetchSemanticsNodes().isNotEmpty() }

/** From the pool to [page], as its menu calls it: "Notes", "Timeline", "Profile and settings". */
internal fun ComposeTestRule.goFromPool(page: String) {
    onPool()
    onNodeWithContentDescription("Menu").performClick()
    waitUntil(10_000) { onAllNodesWithText(page).fetchSemanticsNodes().isNotEmpty() }
    onNodeWithText(page).performClick()
}

/** The pool's line has the cursor, ready to write. */
internal fun ComposeTestRule.onPoolLine() {
    waitUntil(10_000) { onAllNodes(hasContentDescription(LINE) and hasSetTextAction() and isFocused()).fetchSemanticsNodes().isNotEmpty() }
    onNodeWithContentDescription(LINE).assertIsFocused()
}

private const val LINE = "Write a task, or find one"
