package me.pallino.logic.notes

import me.pallino.data.Note
import me.pallino.data.NoteId
import me.pallino.data.sid
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import me.pallino.ui.notes.continueLists
import me.pallino.logic.extractTasks
import org.junit.Assert.assertEquals
import org.junit.Test

class MarkdownQuotesTest {
    @Test
    fun linesOfAQuoteOneAfterTheOtherAreOneQuote() {
        val blocks = parseBlocks("> first\n> second\n>\n> after a gap\n\n> another")
        assertEquals(listOf(BlockKind.Quote, BlockKind.Quote), blocks.map { it.kind })
        assertEquals("first\nsecond\n\nafter a gap", blocks[0].text)
        assertEquals(listOf(0, 5), blocks.map { it.line })
    }

    @Test
    fun eachMoreMarkIsOneStepDeeper() {
        val blocks = parseBlocks("> outer\n>> inner\n> > also inner\n> outer again")
        assertEquals(listOf(0, 1, 0), blocks.map { it.level })
        assertEquals(listOf("outer", "inner\nalso inner", "outer again"), blocks.map { it.text })
    }

    @Test
    fun linesOfTextRightUnderAQuoteArePartOfIt() {
        // on a phone the words go on the next line without ">"
        val blocks = parseBlocks("> Mind\nRemember the keys\nand the wallet\n\nAfter\n> quote\n- item")
        assertEquals("Mind\nRemember the keys\nand the wallet", blocks[0].text)
        assertEquals(listOf(BlockKind.Quote, BlockKind.Paragraph, BlockKind.Quote, BlockKind.Bullet), blocks.map { it.kind })
        assertEquals("quote", blocks[2].text)
    }

    @Test
    fun enterInAQuoteGoesOnWithItsMark() {
        fun enter(text: String) = continueLists(TextFieldValue(text, TextRange(text.length)), TextFieldValue("$text\n", TextRange(text.length + 1))).text
        assertEquals("> a\n> ", enter("> a"))
        assertEquals(">> deep\n>> ", enter(">> deep"))
        // on an empty one the quote ends, with an empty line: what is written next is out of it
        assertEquals("> a\n\n", enter("> a\n> "))
        assertEquals(listOf(BlockKind.Quote, BlockKind.Paragraph), parseBlocks(enter("> a\n> ") + "after").map { it.kind })
    }

    @Test
    fun tasksFromQuotesAndNumberedItemsAreTheirWords() {
        val note = Note(NoteId("n"), sid(0), "Plan", "> Call Luca tomorrow\n1. Book the room tomorrow\n2) Pay rent friday")
        assertEquals(listOf("Call Luca", "Book the room", "Pay rent"), extractTasks(note, emptyList()).map { it.task.title })
    }
}
