package com.gabriele.pallino.ui.notes

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.NoteType
import com.gabriele.pallino.data.TestData
import com.gabriele.pallino.data.notes.NoteCursor
import com.gabriele.pallino.ui.NoteDetailScreen
import com.gabriele.pallino.ui.Toaster
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Writing is comfortable at once: the line with the cursor is in the upper part of the room left, clear of the bar at
 * the top, of the buttons floating at the bottom and of the keyboard (a page made shorter, as the keyboard makes it),
 * also while writing on; and Preview starts from where the cursor was.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class NoteWritingComfortScreenTest {
    @get:Rule val rule = createComposeRule()

    private val long = (1..80).joinToString("\n\n") { "Paragraph $it of the thesis notes." }
    private val nearTheEnd = long.indexOf("Paragraph 70")
    private val list = (1..40).joinToString("\n") { "- [ ] Item $it" }

    /** The page's height: 900, or less while the keyboard is up. */
    private var height by mutableStateOf(900.dp)

    private fun open(body: String, type: NoteType = NoteType.Note, kept: NoteCursor? = null): Note {
        val data = TestData()
        val note = data.store.addNote(Note(NoteId.new(), data.store.spaces.first().id, "Thesis", body, type = type))
        kept?.let { data.cursors.kept[note.id] = it }
        rule.setContent { Box(Modifier.fillMaxWidth().height(height)) { NoteDetailScreen(data, note.id, Toaster(), onBack = {}) } }
        return note
    }

    private fun keyboardUp() {
        height = 520.dp
        rule.waitForIdle()
    }

    private fun top(description: String) = rule.onNodeWithContentDescription(description).fetchSemanticsNode().boundsInRoot.top
    private fun bottom(description: String) = rule.onNodeWithContentDescription(description).fetchSemanticsNode().boundsInRoot.bottom

    /** The line with the cursor in the text, from its top to its bottom on the screen. */
    private fun cursorLine(): ClosedFloatingPointRange<Float> {
        val node = rule.onNodeWithContentDescription("Note Markdown").fetchSemanticsNode()
        val layouts = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts)
        val at = node.config[SemanticsProperties.TextSelectionRange].end
        val line = layouts.first().getCursorRect(at)
        val y = node.positionInRoot.y
        return (y + line.top)..(y + line.bottom)
    }

    /** Between the bar at the top and the floating buttons, in the upper part of the room. */
    private fun assertComfortable(what: String = "the cursor's line") {
        rule.waitForIdle()
        val line = cursorLine()
        val roomTop = bottom("Back")
        val buttons = top("Preview")
        assertTrue("$what at $line, under the bar ending at $roomTop", line.start >= roomTop)
        assertTrue("$what at $line, above the buttons starting at $buttons", line.endInclusive <= buttons)
        assertTrue("$what at $line, in the upper part of ${roomTop}..$buttons", line.start <= roomTop + (buttons - roomTop) * 0.65f)
    }

    @Test fun editPutsTheLineWithTheCursorWhereItIsComfortableToWrite() {
        open(long, kept = NoteCursor(nearTheEnd))
        rule.onNodeWithContentDescription("Edit").performClick()
        rule.onNodeWithContentDescription("Note Markdown").assertIsFocused()
        assertComfortable()
    }

    @Test fun theKeyboardComingTakesTheLineUpWithIt() {
        open(long, kept = NoteCursor(nearTheEnd))
        rule.onNodeWithContentDescription("Edit").performClick()
        assertComfortable()
        keyboardUp()
        assertComfortable("with the keyboard, the cursor's line")
    }

    @Test fun writingOnTheTextGoesUpAndTheCursorNeverGoesUnderTheButtons() {
        open(long, kept = NoteCursor(nearTheEnd))
        rule.onNodeWithContentDescription("Edit").performClick()
        keyboardUp()
        repeat(25) { i ->
            rule.onNodeWithContentDescription("Note Markdown").performTextInput("\nA new line, number $i, written on.")
            assertComfortable("after ${i + 1} new lines, the cursor's line")
        }
    }

    @Test fun writingAtTheEndOfTheNoteToo() {
        open(long, kept = NoteCursor(long.length))
        rule.onNodeWithContentDescription("Edit").performClick()
        keyboardUp()
        repeat(12) { i ->
            rule.onNodeWithContentDescription("Note Markdown").performTextInput("\n\nOne more paragraph, $i.")
            assertComfortable("at the end, after ${i + 1} paragraphs, the cursor's line")
        }
    }

    @Test fun aTapOnALineLowDownTakesItUpToWriteThere() {
        open(long)
        rule.onNodeWithContentDescription("Edit").performClick()
        // a line just above the buttons
        val y = top("Preview") - 40f
        rule.onNodeWithContentDescription("Note Markdown").performTouchInput {
            click(Offset(width / 3f, y - rule.onNodeWithContentDescription("Note Markdown").fetchSemanticsNode().positionInRoot.y))
        }
        rule.onNodeWithContentDescription("Note Markdown").assertIsFocused()
        assertComfortable("tapped low down, the cursor's line")
        keyboardUp()
        assertComfortable("tapped, with the keyboard, the cursor's line")
    }

    @Test fun previewStartsFromWhereTheCursorWas() {
        open(long, kept = NoteCursor(long.indexOf("Paragraph 20")))
        rule.onNodeWithContentDescription("Edit").performClick()
        // writing there
        rule.onNodeWithContentDescription("Note Markdown").performTextInput("Still ")
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Preview").performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithText("Paragraph 20 of the thesis notes.", substring = true).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Paragraph 20 of the thesis notes.", substring = true).assertIsDisplayed()
        assertTrue(rule.onAllNodesWithText("Paragraph 1 of the thesis notes.").fetchSemanticsNodes().isEmpty())
        assertInTheUpperPart("Paragraph 20 of the thesis notes.")
    }

    @Test fun openingTheNoteStartsFromWhereTheCursorWasLeft() {
        open(long, kept = NoteCursor(long.indexOf("Paragraph 40")))
        rule.waitUntil(5_000) { rule.onAllNodesWithText("Paragraph 40 of the thesis notes.").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Paragraph 40 of the thesis notes.").assertIsDisplayed()
        assertTrue(rule.onAllNodesWithText("Paragraph 1 of the thesis notes.").fetchSemanticsNodes().isEmpty())
        assertInTheUpperPart("Paragraph 40 of the thesis notes.")
    }

    @Test fun nearTheEndThePreviewShowsTheCursorsBlockWithTheEndOfTheNote() {
        open(long, kept = NoteCursor(nearTheEnd))
        rule.waitUntil(5_000) { rule.onAllNodesWithText("Paragraph 70 of the thesis notes.").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Paragraph 70 of the thesis notes.").assertIsDisplayed()
        rule.onNodeWithText("Paragraph 80 of the thesis notes.").assertIsDisplayed()
        // as high as the end of the text lets it go: the paragraphs before it are in sight too
        rule.onNodeWithText("Paragraph 66 of the thesis notes.").assertIsDisplayed()
    }

    /** The block of the preview with [text] is in the upper half of the room, under the bar, with what comes before it above. */
    private fun assertInTheUpperPart(text: String) {
        rule.waitForIdle()
        val y = rule.onNodeWithText(text, substring = true).fetchSemanticsNode().positionInRoot.y
        val roomTop = bottom("Back")
        val roomBottom = top("Edit")
        assertTrue("$text at $y, in ${roomTop}..$roomBottom: not low down", y <= roomTop + (roomBottom - roomTop) * 0.5f)
        assertTrue("$text at $y, under $roomTop, with some text above it", y >= roomTop + (roomBottom - roomTop) * 0.15f)
    }

    @Test fun withNoCursorLeftThePreviewStartsAtTheTop() {
        open(long)
        rule.onNodeWithText("Paragraph 1 of the thesis notes.").assertIsDisplayed()
        // Edit and back without writing: still the top
        rule.onNodeWithContentDescription("Edit").performClick()
        rule.onNodeWithContentDescription("Preview").performClick()
        rule.onNodeWithText("Paragraph 1 of the thesis notes.").assertIsDisplayed()
    }

    @Test fun aListComesBackToItsItemComfortablyWithTheKeyboardAndInPreview() {
        open(list, NoteType.List, kept = NoteCursor(2, item = 34))
        // the preview starts from the item
        rule.waitUntil(5_000) { rule.onAllNodesWithText("Item 35").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Item 35").assertIsDisplayed()
        rule.onNodeWithContentDescription("Edit").performClick()
        rule.waitUntil(5_000) { runCatching { rule.onNodeWithText("Item 35").assertIsFocused() }.isSuccess }
        fun assertItemComfortable(what: String) {
            rule.waitForIdle()
            val node = rule.onNodeWithText("Item 35").fetchSemanticsNode()
            val itemTop = node.positionInRoot.y
            val itemBottom = itemTop + node.size.height
            val roomTop = bottom("Back")
            val bar = rule.onNodeWithContentDescription("Style: Checks").fetchSemanticsNode().boundsInRoot.top
            assertTrue("$what at $itemTop..$itemBottom, under $roomTop", itemTop >= roomTop)
            assertTrue("$what at $itemTop..$itemBottom, above the bar at $bar", itemBottom <= bar)
        }
        assertItemComfortable("the item")
        keyboardUp()
        assertItemComfortable("with the keyboard, the item")
    }

    @Test fun theKeyboardGoingDownLeavesTheLineInSight() {
        open(long, kept = NoteCursor(nearTheEnd))
        rule.onNodeWithContentDescription("Edit").performClick()
        keyboardUp()
        rule.onNodeWithContentDescription("Note Markdown").performTextInput("\nWritten with the keyboard up.")
        height = 900.dp
        assertComfortable("with the keyboard down again, the cursor's line")
    }

    @Test fun aShortNoteDoesntMove() {
        val short = "Buy the tickets.\n\nCall Luca about Saturday."
        open(short, kept = NoteCursor(short.length))
        rule.onNodeWithContentDescription("Edit").performClick()
        rule.onNodeWithContentDescription("Note Markdown").assertIsFocused()
        assertComfortable()
        // all of it in sight, from its first line
        val field = rule.onNodeWithContentDescription("Note Markdown").fetchSemanticsNode()
        assertTrue("the text starts under the bar, at ${field.positionInRoot.y}", field.positionInRoot.y >= bottom("Back"))
    }
}
