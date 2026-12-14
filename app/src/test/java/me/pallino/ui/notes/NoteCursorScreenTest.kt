package me.pallino.ui.notes

import me.pallino.ui.startWriting
import me.pallino.ui.lockNote
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import me.pallino.data.Note
import me.pallino.data.NoteId
import me.pallino.data.NoteType
import me.pallino.data.TestData
import me.pallino.data.notes.NoteCursor
import me.pallino.ui.NoteDetailScreen
import me.pallino.ui.Toaster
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
        rule.startWriting()
        rule.onNodeWithContentDescription("Note Markdown").performClick().performTextInputSelection(TextRange(nearTheEnd))
        rule.lockNote()
        rule.waitUntil(5_000) { data.cursors.kept[note.id] == NoteCursor(nearTheEnd) }
        // Edit again: focused where it was, the text scrolled to it
        rule.startWriting()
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
        rule.startWriting()
        rule.onNodeWithContentDescription("Note Markdown").assertIsFocused()
        assertEquals(TextRange(nearTheEnd), selection("Note Markdown"))
        rule.waitUntil(5_000) { rule.onNodeWithContentDescription("Note Markdown").fetchSemanticsNode().positionInRoot.y < 0f }
    }

}
