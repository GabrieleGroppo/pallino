package me.pallino.logic.notes

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import me.pallino.data.Note
import me.pallino.data.NoteId
import me.pallino.data.local.NoteRows
import me.pallino.data.local.toModel
import me.pallino.data.local.toRows
import me.pallino.data.sid
import me.pallino.data.withPlainLineEnds
import me.pallino.logic.NoteStats
import me.pallino.ui.notes.noteTextTyped
import me.pallino.logic.parseNoteMarkdown
import me.pallino.logic.toggleTodoLine
import org.junit.Assert.assertEquals
import org.junit.Test

/** What reads a note knows lines ending in "\n": text from Windows gets there through a backup, a file or a paste. */
class WindowsLineEndsTest {
    private val windows = "# Title\r\n- a\r\n- [ ] b\r\n```\r\n#code\r\n```\r\n| a | b |\r\n|---|---|\r\n| 1 | 2 |\r\n"
    private val plain = windows.replace("\r", "")

    private fun pasted(text: String, cursor: Int = text.length) = noteTextTyped(TextFieldValue(""), TextFieldValue(text, TextRange(cursor)))

    @Test
    fun everyKindOfLineEndBecomesOne() {
        assertEquals("a\nb\nc\n\nd", "a\r\nb\rc\n\r\nd".withPlainLineEnds())
        val same = "no line end to change"
        assertEquals(true, same.withPlainLineEnds() === same)
    }

    @Test
    fun aNoteSavedWithThemReadsLikeAnyOther() {
        val rows = Note(NoteId("n"), sid(0), "Title", windows).toRows(0L)
        val note = NoteRows(rows.note, rows.body, rows.tags).toModel()
        assertEquals(plain, note.body)
        assertEquals(
            listOf(BlockKind.H1, BlockKind.Bullet, BlockKind.Todo, BlockKind.Code) + List(3) { BlockKind.Paragraph },
            parseBlocks(note.body).map { it.kind },
        )
        assertEquals(1, NoteStats(note.body).todos)
        assertEquals("- [x] b", toggleTodoLine(note.body, 2).split('\n')[2])
    }

    @Test
    fun aPasteHasNone() {
        val typed = pasted(windows)
        assertEquals(plain, typed.text)
        assertEquals(TextRange(plain.length), typed.selection)
    }

    @Test
    fun theCursorStaysWhereItWas() {
        assertEquals(TextRange(3), pasted("a\r\nb\r\nc", cursor = 4).selection)
    }

    @Test
    fun aFileHasNone() {
        assertEquals("# Title\nWords\nMore", parseNoteMarkdown("# Title\r\nWords\r\nMore\r\n").body)
        assertEquals("# Title\nWords\nMore", parseNoteMarkdown("# Title\rWords\rMore\r").body)
    }

    @Test
    fun whatIsPastedStillLinksAndListsGoOn() {
        val old = TextFieldValue("the docs", TextRange(0, 8))
        assertEquals("[the docs](https://x.org)", noteTextTyped(old, TextFieldValue("https://x.org\r\n", TextRange(15))).text)
        val list = TextFieldValue("- a", TextRange(3))
        assertEquals("- a\n- ", noteTextTyped(list, TextFieldValue("- a\n", TextRange(4))).text)
    }
}
