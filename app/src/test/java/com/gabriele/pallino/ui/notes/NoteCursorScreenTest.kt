package com.gabriele.pallino.ui.notes

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.NoteType
import com.gabriele.pallino.data.TestData
import com.gabriele.pallino.data.notes.NoteCursor
import com.gabriele.pallino.ui.NoteDetailScreen
import com.gabriele.pallino.ui.Toaster
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Writing goes on where it stopped: Edit puts the cursor back where it was left, and the text scrolls to it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class NoteCursorScreenTest {
    @get:Rule val rule = createComposeRule()

    private val long = (1..80).joinToString("\n\n") { "Paragraph $it of the thesis notes." }
    private val nearTheEnd = long.indexOf("Paragraph 70")

    private fun TestData.note(body: String, type: NoteType = NoteType.Note): Note =
        store.addNote(Note(NoteId.new(), store.spaces.first().id, "Thesis", body, type = type))

    private fun selection(description: String) =
        rule.onNodeWithContentDescription(description).fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange]

    @Test fun whereTheCursorWasLeftIsKeptAndEditGoesBackThere() {
        val data = TestData()
        val note = data.note(long)
        rule.setContent { NoteDetailScreen(data, note.id, Toaster(), onBack = {}) }
        rule.onNodeWithContentDescription("Edit").performClick()
        rule.onNodeWithContentDescription("Note Markdown").performClick().performTextInputSelection(TextRange(nearTheEnd))
        rule.onNodeWithContentDescription("Preview").performClick()
        rule.waitUntil(5_000) { data.cursors.kept[note.id] == NoteCursor(nearTheEnd) }
        // Edit again: focused where it was, the text scrolled to it
        rule.onNodeWithContentDescription("Edit").performClick()
        rule.onNodeWithContentDescription("Note Markdown").assertIsFocused()
        assertEquals(TextRange(nearTheEnd), selection("Note Markdown"))
        rule.waitUntil(5_000) { rule.onNodeWithContentDescription("Note Markdown").fetchSemanticsNode().positionInRoot.y < 0f }
    }

    @Test fun afterTheAppWasClosedEditGoesBackWhereTheCursorWasLeft() {
        val data = TestData()
        val note = data.note(long)
        // left there before the app was closed
        data.cursors.kept[note.id] = NoteCursor(nearTheEnd)
        rule.setContent { NoteDetailScreen(data, note.id, Toaster(), onBack = {}) }
        rule.onNodeWithContentDescription("Edit").performClick()
        rule.onNodeWithContentDescription("Note Markdown").assertIsFocused()
        assertEquals(TextRange(nearTheEnd), selection("Note Markdown"))
        rule.waitUntil(5_000) { rule.onNodeWithContentDescription("Note Markdown").fetchSemanticsNode().positionInRoot.y < 0f }
    }

    @Test fun aListKeepsTheItemWithTheCursor() {
        val data = TestData()
        val list = data.note((1..40).joinToString("\n") { "- [ ] Item $it" }, NoteType.List)
        rule.setContent { NoteDetailScreen(data, list.id, Toaster(), onBack = {}) }
        rule.onNodeWithContentDescription("Edit").performClick()
        rule.onNodeWithText("Item 3").performClick().performTextInputSelection(TextRange(1))
        rule.onNodeWithContentDescription("Preview").performClick()
        rule.waitUntil(5_000) { data.cursors.kept[list.id] == NoteCursor(1, item = 2) }
    }

    @Test fun aListGoesBackToTheItemWithTheCursorScrolledToIt() {
        val data = TestData()
        val list = data.note((1..40).joinToString("\n") { "- [ ] Item $it" }, NoteType.List)
        data.cursors.kept[list.id] = NoteCursor(2, item = 34)
        rule.setContent { NoteDetailScreen(data, list.id, Toaster(), onBack = {}) }
        rule.onNodeWithContentDescription("Edit").performClick()
        rule.waitUntil(5_000) { runCatching { rule.onNodeWithText("Item 35").assertIsFocused() }.isSuccess }
        assertEquals(TextRange(2), rule.onNodeWithText("Item 35").fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange])
        // on screen: the first items have gone up
        rule.waitUntil(5_000) { rule.onNodeWithText("Item 1").fetchSemanticsNode().positionInRoot.y < 0f }
    }
}
