package me.pallino.ui.notes

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.performTextInput
import me.pallino.ui.startWriting
import me.pallino.ui.lockNote
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import me.pallino.data.Note
import me.pallino.data.NoteId
import me.pallino.data.TestData
import me.pallino.ui.NoteDetailScreen
import me.pallino.ui.Toaster
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The bar over the keyboard while a note is written: what it writes is saved, and Undo takes it back. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class NoteFormatBarScreenTest {
    @get:Rule val rule = createComposeRule()

    private fun TestData.body(id: NoteId) = store.note(id)?.body

    private fun written() = rule.onNodeWithContentDescription("Note").fetchSemanticsNode().config[SemanticsProperties.EditableText].text

    @Test fun theBarWritesTheMarkdownAndUndoTakesItBack() {
        val data = TestData()
        val note = data.store.addNote(Note(NoteId.new(), data.store.spaces.first().id, "Shopping", "Buy milk"))
        rule.setContent { NoteDetailScreen(data, note.id, Toaster(), onBack = {}) }
        rule.startWriting()
        rule.onNodeWithContentDescription("Note").performClick().performTextInputSelection(TextRange(4, 8))

        rule.onNodeWithContentDescription("Bold").performClick()
        assertEquals("Buy **milk**", written())

        // a list of the bar: the heading of the line the cursor is on
        rule.onNodeWithContentDescription("Heading").performClick()
        rule.onNodeWithText("Heading 2").performClick()
        assertEquals("## Buy **milk**", written())

        // at the end of the bar, that scrolls sideways
        rule.onNodeWithContentDescription("More formatting").performScrollTo().performClick()
        rule.onNodeWithText("Undo").performClick()
        assertEquals("Buy **milk**", written())
        // and it is saved
        rule.lockNote()
        rule.waitUntil(5_000) { data.body(note.id) == "Buy **milk**" }
    }

    @Test fun itIsThereOnlyWhileOneWritesAndSlashOnlyWhereThereAreKeys() {
        val data = TestData()
        val note = data.store.addNote(Note(NoteId.new(), data.store.spaces.first().id, "Shopping", "Buy milk"))
        rule.setContent { NoteDetailScreen(data, note.id, Toaster(), onBack = {}) }
        rule.onAllNodesWithContentDescription("Formatting").assertCountEquals(0)
        rule.onNodeWithContentDescription("Note").performClick()
        rule.onNodeWithContentDescription("Formatting").assertIsDisplayed()
        rule.onNodeWithContentDescription("Note").performTextInput(" /")
        rule.onAllNodesWithContentDescription("Blocks").assertCountEquals(0)
        rule.onNodeWithContentDescription("Lists").performClick()
        rule.onNodeWithText("To-do list").performClick()
        assertTrue(written().startsWith("- [ ] "))
        rule.lockNote()
        rule.onAllNodesWithContentDescription("Formatting").assertCountEquals(0)
    }
}
