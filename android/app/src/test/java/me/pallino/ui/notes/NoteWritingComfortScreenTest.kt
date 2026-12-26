package me.pallino.ui.notes

import me.pallino.ui.startWriting
import me.pallino.ui.lockNote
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
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import me.pallino.data.Note
import me.pallino.data.NoteId
import me.pallino.data.NoteType
import me.pallino.data.TestData
import me.pallino.data.notes.NoteCursor
import me.pallino.data.notes.NoteMode
import me.pallino.ui.NoteDetailScreen
import me.pallino.ui.Toaster
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Writing is comfortable at once: the line with the cursor is in the upper part of the room left, clear of the bar at
 * the top, of the one over the keyboard and of the keyboard (a page made shorter, as the keyboard makes it),
 * also while writing on. Locking preserves the layout of the text.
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

    private fun open(body: String, type: NoteType = NoteType.Note, kept: NoteCursor? = null, locked: Boolean = false): Note {
        val data = TestData()
        val note = data.store.addNote(Note(NoteId.new(), data.store.spaces.first().id, "Thesis", body, type = type))
        kept?.let { data.cursors.kept[note.id] = it }
        if (locked) data.modes.kept[note.id] = NoteMode(locked = true)
        rule.setContent { Box(Modifier.fillMaxWidth().height(height)) { NoteDetailScreen(data, note.id, Toaster(), onBack = {}) } }
        return note
    }

    private fun keyboardUp() {
        height = 520.dp
        rule.waitForIdle()
    }

    private fun bottom(description: String) = rule.onNodeWithContentDescription(description).fetchSemanticsNode().boundsInRoot.bottom

    /** The line with the cursor in the text, from its top to its bottom on the screen. */
    private fun cursorLine(): ClosedFloatingPointRange<Float> {
        val node = rule.onNodeWithContentDescription("Note").fetchSemanticsNode()
        val layouts = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts)
        val at = node.config[SemanticsProperties.TextSelectionRange].end
        val line = layouts.first().getCursorRect(at)
        val y = node.positionInRoot.y
        return (y + line.top)..(y + line.bottom)
    }

    /** Between the bar at the top and the one over the keyboard, in the upper part of the room. */
    private fun assertComfortable(what: String = "the cursor's line") {
        rule.waitForIdle()
        val line = cursorLine()
        val roomTop = bottom("Back")
        val end = rule.onNodeWithContentDescription("Formatting").fetchSemanticsNode().boundsInRoot.top
        assertTrue("$what at $line, under the bar ending at $roomTop", line.start >= roomTop)
        assertTrue("$what at $line, above the end at $end", line.endInclusive <= end)
        assertTrue("$what at $line, in the upper part of ${roomTop}..$end", line.start <= roomTop + (end - roomTop) * 0.65f)
    }

    @Test fun editPutsTheLineWithTheCursorWhereItIsComfortableToWrite() {
        open(long, kept = NoteCursor(nearTheEnd))
        rule.startWriting()
        rule.onNodeWithContentDescription("Note").assertIsFocused()
        assertComfortable()
    }

    @Test fun theKeyboardComingTakesTheLineUpWithIt() {
        open(long, kept = NoteCursor(nearTheEnd))
        rule.startWriting()
        assertComfortable()
        keyboardUp()
        assertComfortable("with the keyboard, the cursor's line")
    }

    @Test fun writingOnTheTextGoesUpAndTheCursorNeverGoesUnderTheBar() {
        open(long, kept = NoteCursor(nearTheEnd))
        rule.startWriting()
        keyboardUp()
        repeat(25) { i ->
            rule.onNodeWithContentDescription("Note").performTextInput("\nA new line, number $i, written on.")
            assertComfortable("after ${i + 1} new lines, the cursor's line")
        }
    }

    @Test fun writingAtTheEndOfTheNoteToo() {
        open(long, kept = NoteCursor(long.length))
        rule.startWriting()
        keyboardUp()
        repeat(12) { i ->
            rule.onNodeWithContentDescription("Note").performTextInput("\n\nOne more paragraph, $i.")
            assertComfortable("at the end, after ${i + 1} paragraphs, the cursor's line")
        }
    }

    @Test fun aTapOnALineLowDownTakesItUpToWriteThere() {
        open(long)
        rule.startWriting()
        // a line low down, at the end of the room the text has
        val y = rule.onNodeWithContentDescription("Note").fetchSemanticsNode().boundsInRoot.bottom - 40f
        rule.onNodeWithContentDescription("Note").performTouchInput {
            click(Offset(width / 3f, y - rule.onNodeWithContentDescription("Note").fetchSemanticsNode().positionInRoot.y))
        }
        rule.onNodeWithContentDescription("Note").assertIsFocused()
        assertComfortable("tapped low down, the cursor's line")
        keyboardUp()
        assertComfortable("tapped, with the keyboard, the cursor's line")
    }

    @Test fun lockingAndUnlockingKeepTheSameScrollPosition() {
        open(long, kept = NoteCursor(long.indexOf("Paragraph 20")))
        rule.startWriting()
        val field = rule.onNodeWithContentDescription("Note")
        field.performTextInput("Still ")
        rule.waitForIdle()
        val y = field.fetchSemanticsNode().positionInRoot.y
        assertTrue(y < 0f)
        rule.lockNote()
        assertEquals(y, field.fetchSemanticsNode().positionInRoot.y, 1f)
        rule.onNodeWithContentDescription("Locked").performClick()
        field.assertIsNotFocused()
        assertEquals(y, field.fetchSemanticsNode().positionInRoot.y, 1f)
    }

    private fun opensAtCursor(locked: Boolean) {
        open(long, kept = NoteCursor(long.indexOf("Paragraph 40")), locked = locked)
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Note").assertIsNotFocused()
        val y = cursorLine().start
        val roomTop = bottom("Back")
        assertTrue("the line at $y, under the bar at $roomTop", y >= roomTop)
        assertTrue("the line at $y, near the top", y <= roomTop + 200f)
    }

    @Test fun openingLockedStartsWhereTheCursorWasLeft() = opensAtCursor(true)

    @Test fun openingUnlockedStartsWhereTheCursorWasLeft() = opensAtCursor(false)

    @Test fun nearTheEndTheLockedPageShowsTheLastLine() {
        open(long, kept = NoteCursor(long.indexOf("Paragraph 76")), locked = true)
        val node = rule.onNodeWithContentDescription("Note").fetchSemanticsNode()
        val room = rule.onRoot().fetchSemanticsNode().size.height
        assertTrue(cursorLine().start >= bottom("Back"))
        assertTrue(node.positionInRoot.y + node.size.height <= room)
    }

    @Test fun withNoCursorLeftThePageStartsAtTheTop() {
        open(long, locked = true)
        val field = rule.onNodeWithContentDescription("Note")
        assertTrue(field.fetchSemanticsNode().positionInRoot.y >= bottom("Back"))
        rule.onNodeWithContentDescription("Locked").performClick()
        rule.lockNote()
        assertTrue(field.fetchSemanticsNode().positionInRoot.y >= bottom("Back"))
    }

    @Test fun theKeyboardGoingDownLeavesTheLineInSight() {
        open(long, kept = NoteCursor(nearTheEnd))
        rule.startWriting()
        keyboardUp()
        rule.onNodeWithContentDescription("Note").performTextInput("\nWritten with the keyboard up.")
        height = 900.dp
        assertComfortable("with the keyboard down again, the cursor's line")
    }

    @Test fun aShortNoteDoesntMove() {
        val short = "Buy the tickets.\n\nCall Luca about Saturday."
        open(short, kept = NoteCursor(short.length))
        rule.startWriting()
        rule.onNodeWithContentDescription("Note").assertIsFocused()
        assertComfortable()
        // all of it in sight, from its first line
        val field = rule.onNodeWithContentDescription("Note").fetchSemanticsNode()
        assertTrue("the text starts under the bar, at ${field.positionInRoot.y}", field.positionInRoot.y >= bottom("Back"))
    }
}
