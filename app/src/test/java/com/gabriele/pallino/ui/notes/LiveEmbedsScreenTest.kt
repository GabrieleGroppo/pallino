package com.gabriele.pallino.ui.notes

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTextInput
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.TestData
import com.gabriele.pallino.data.notes.NoteCursor
import com.gabriele.pallino.ui.NoteDetailScreen
import com.gabriele.pallino.ui.Toaster
import com.gabriele.pallino.ui.startWriting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Writing in Live, the parts drawn whole stay as they are drawn: a key typed before a code block moves it, but doesn't
 * make it again (the flicker of a block taken away and drawn anew at each key), nor takes it away for a frame.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class LiveEmbedsScreenTest {
    @get:Rule val rule = createComposeRule()

    private val intro = "Some words before the code"
    private val body = "$intro\n\n```kotlin\nval answer = 42\n```\n\nAnd some after it."

    private fun copyButton() = rule.onNodeWithContentDescription("Copy code", useUnmergedTree = true).fetchSemanticsNode()

    /** How far down the text the code block is: the page scrolls as the text is written, the text with it. */
    private fun blockInText() = copyButton().boundsInRoot.top -
        rule.onNodeWithContentDescription("Note Markdown").fetchSemanticsNode().boundsInRoot.top

    @Test fun typingBeforeACodeBlockKeepsTheBlockDrawn() {
        val data = TestData()
        val note = data.store.addNote(Note(NoteId.new(), data.store.spaces.first().id, "Code", body))
        // writing at the end of the first line, before the block
        data.cursors.kept[note.id] = NoteCursor(intro.length)
        rule.setContent { NoteDetailScreen(data, note.id, Toaster(), onBack = {}) }
        rule.startWriting()
        rule.waitForIdle()
        val drawn = copyButton()
        val top = blockInText()
        rule.mainClock.autoAdvance = false
        "!".forEach { key ->
            rule.onNodeWithContentDescription("Note Markdown").performTextInput(key.toString())
            // the frame of the key, as the text is laid out again: the block is still there
            rule.mainClock.advanceTimeByFrame()
            assertTrue(
                "the code block stays drawn while the key is taken in",
                rule.onAllNodesWithContentDescription("Copy code", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty(),
            )
        }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        val after = copyButton()
        assertEquals("the same block, not one made again", drawn.id, after.id)
        assertEquals("on the same line", top, blockInText(), 0.5f)
        assertTrue(rule.onNodeWithContentDescription("Note Markdown").fetchSemanticsNode().config[SemanticsProperties.EditableText].text.startsWith("$intro!\n"))
    }

    @Test fun aNewLineBeforeABlockTakesItDownAtOnce() {
        val data = TestData()
        val note = data.store.addNote(Note(NoteId.new(), data.store.spaces.first().id, "Code", body))
        data.cursors.kept[note.id] = NoteCursor(intro.length)
        rule.setContent { NoteDetailScreen(data, note.id, Toaster(), onBack = {}) }
        rule.startWriting()
        rule.waitForIdle()
        val before = copyButton()
        val top = blockInText()
        rule.onNodeWithContentDescription("Note Markdown").performTextInput("\nOne more line")
        rule.waitForIdle()
        assertEquals("the same block, not one made again", before.id, copyButton().id)
        val now = blockInText()
        assertTrue("the block went down a line with the text: $top -> $now", now > top + 20f)
    }

    @Test fun aPartIsKnownByWhatItHoldsNotByWhereItStarts() {
        val room = { _: com.gabriele.pallino.logic.notes.LiveMarkdown.Embed -> 2 }
        val text = "Intro\n\n```\nsame\n```\n\n```\nsame\n```\n\n```\nother\n```\n"
        val keys = embedKeys(com.gabriele.pallino.logic.notes.LiveMarkdown.of(text, room = room).embeds).map { it.first }
        // two blocks alike are told apart by their order
        assertEquals(listOf(0, 1, 0), keys.map { it.nth })
        val typed = embedKeys(com.gabriele.pallino.logic.notes.LiveMarkdown.of("More words. $text", room = room).embeds).map { it.first }
        assertEquals(keys, typed)
    }
}
