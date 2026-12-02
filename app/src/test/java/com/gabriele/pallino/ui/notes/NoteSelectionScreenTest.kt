package com.gabriele.pallino.ui.notes

import com.gabriele.pallino.ui.startWriting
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
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.TestData
import com.gabriele.pallino.ui.NoteDetailScreen
import com.gabriele.pallino.ui.Toaster
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * Selecting words in a note's text as in any editor: held and dragged, they keep both handles, where the finger left
 * them, and the page stays still under the finger; only what is written brings the line up. API 27, as from 28 the
 * selection's magnifier needs a real window; native graphics, so that a touch lands on the words under it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [27], qualifiers = "w400dp-h900dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NoteSelectionScreenTest {
    @get:Rule val rule = createComposeRule()

    private val long = (1..80).joinToString("\n") { "Paragraph $it of the thesis notes." }

    /** The page's height: 520, as the keyboard leaves it. */
    private var height by mutableStateOf(900.dp)

    private fun writing() {
        val data = TestData()
        val note = data.store.addNote(Note(NoteId.new(), data.store.spaces.first().id, "Thesis", long))
        rule.setContent { Box(Modifier.fillMaxWidth().height(height)) { NoteDetailScreen(data, note.id, Toaster(), onBack = {}) } }
        rule.startWriting()
        height = 520.dp
        rule.waitForIdle()
        // a tap on the first lines starts writing there
        field().performTouchInput { click(Offset(width / 2f, 40f)) }
        rule.waitForIdle()
    }

    private fun field() = rule.onNodeWithContentDescription("Note Markdown")
    private fun fieldTop() = field().fetchSemanticsNode().positionInRoot.y
    private fun selection(): TextRange = field().fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange]

    private fun layout(): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        field().fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts)
        return layouts.first()
    }

    /** A handle shown, by its kind (SelectionStart, SelectionEnd, Cursor) and where it points, on the screen. */
    private data class ShownHandle(val kind: String, val y: Float)

    /** The handles on the screen. Their semantics are internal to Compose: read from what they say of themselves. */
    private fun handles(): List<ShownHandle> {
        rule.waitForIdle()
        val top = fieldTop()
        return rule.onAllNodes(SemanticsMatcher("a handle") { n -> n.config.any { it.key.name == "SelectionHandleInfo" } }, useUnmergedTree = true)
            .fetchSemanticsNodes().map { n -> n.config.first { it.key.name == "SelectionHandleInfo" }.value.toString() }
            .mapNotNull { Regex("""handle=(\w+), position=Offset\(([-\d.]+), ([-\d.]+)\).*visible=true""").find(it) }
            .map { ShownHandle(it.groupValues[1], top + it.groupValues[3].toFloat()) }
    }

    @Test fun wordsHeldAndDraggedDownKeepBothHandlesWhereTheFingerLeftThem() {
        writing()
        val top = fieldTop()
        val line = layout().let { it.getLineBottom(0) - it.getLineTop(0) }
        // held on a word of the upper lines, then dragged down eight lines
        val from = Offset(60f, 3.5f * line)
        val to = from + Offset(0f, 8 * line)
        field().performTouchInput {
            down(from)
            advanceEventTime(800)
            repeat(16) { i ->
                moveTo(from + (to - from) * ((i + 1) / 16f))
                advanceEventTime(50)
            }
            up()
        }
        val selected = selection()
        assertFalse("words selected: $selected", selected.collapsed)
        // the page didn't move under the finger
        assertEquals(top, fieldTop(), 1f)
        val shown = handles()
        assertEquals("both handles: $shown", setOf("SelectionStart", "SelectionEnd"), shown.map { it.kind }.toSet())
        // the start on the line it was held on, the end on the line the finger left, each handle under its line
        val text = layout()
        assertEquals("the start's line", text.getLineForVerticalPosition(from.y), text.getLineForOffset(selected.min))
        assertEquals("the end's line", text.getLineForVerticalPosition(to.y), text.getLineForOffset(selected.max))
        for ((kind, at) in listOf("SelectionStart" to selected.min, "SelectionEnd" to selected.max)) {
            val y = shown.first { it.kind == kind }.y
            val under = top + text.getLineBottom(text.getLineForOffset(at))
            assertTrue("$kind at $y, under its line at $under", abs(y - under) <= line / 2)
        }
    }

    @Test fun aTapWhileWritingLeavesThePageStillAndWritingBringsTheLineUp() {
        writing()
        val top = fieldTop()
        val room = rule.onNodeWithContentDescription("Formatting").fetchSemanticsNode().boundsInRoot.top
        // a line low down, just above the buttons
        field().performTouchInput { click(Offset(width / 2f, room - 40f - top)) }
        rule.waitForIdle()
        assertEquals("the page stays where it was under the tap", top, fieldTop(), 1f)
        assertEquals("the cursor's handle", listOf("Cursor"), handles().map { it.kind })
        // writing there brings the line up, clear of the buttons
        field().performTextInput("Still ")
        rule.waitForIdle()
        val at = layout().getCursorRect(selection().end)
        assertTrue("written, the line at ${fieldTop() + at.bottom} goes up from ${room - 40f}", fieldTop() + at.bottom < room - 40f)
    }
}
