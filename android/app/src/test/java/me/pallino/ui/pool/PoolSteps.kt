package me.pallino.ui.pool

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe

/** The whole app is on the pool, where it opens. */
internal fun ComposeTestRule.onPool() = waitUntil(10_000) { onAllNodes(hasContentDescription(LINE) and hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }

/** From the pool to [page]: "Timeline" and "Notes", beside the tasks; "Profile and settings", from the user's page. */
internal fun ComposeTestRule.goFromPool(page: String) {
    onPool()
    if (page == "Timeline" || page == "Notes") {
        val (from, to) = if (page == "Timeline") 0.2f to 0.95f else 0.8f to 0.05f
        onNode(isRoot()).performTouchInput { swipe(Offset(width * from, height * 0.75f), Offset(width * to, height * 0.75f), 250) }
        return onPage(page)
    }
    onNodeWithContentDescription("Profile").performClick()
    waitUntil(10_000) { onAllNodesWithText("Profile and settings").fetchSemanticsNodes().isNotEmpty() }
    waitForIdle() // the page has come all the way
    onNodeWithText("Profile and settings").performScrollTo().performClick()
}

/** One is on [page], as the icon at its top says; what is left of another is out of sight. */
internal fun ComposeTestRule.onPage(page: String) {
    fun inSight(p: String) = onAllNodes(hasContentDescription(p) and !isSelectable()).fetchSemanticsNodes().any { it.boundsInRoot.width > 0f }
    waitUntil(10_000) { listOf("Timeline", "Tasks", "Notes").all { p -> inSight(p) == (p == page) } }
    waitForIdle()
}

/** The pool's line has the cursor, ready to write. */
internal fun ComposeTestRule.onPoolLine() {
    waitUntil(10_000) { onAllNodes(hasContentDescription(LINE) and hasSetTextAction() and isFocused()).fetchSemanticsNodes().isNotEmpty() }
    onNodeWithContentDescription(LINE).assertIsFocused()
}

/** What is on the line made a task: its button opens the sheet, which adds it and is closed. */
internal fun ComposeTestRule.addFromLine() {
    waitUntil(10_000) { onAllNodes(hasContentDescription("Make it a task")).fetchSemanticsNodes().isNotEmpty() }
    onNodeWithContentDescription("Make it a task").performClick()
    waitForIdle()
    onNodeWithContentDescription("Add task").performClick()
    waitForIdle()
    onNodeWithContentDescription("Close the new task").performClick()
    waitForIdle()
}

private const val LINE = "Write a task, or find anything"
