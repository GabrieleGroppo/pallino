package com.gabriele.pallino.logic.notes

import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.NoteType
import com.gabriele.pallino.data.sid
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.gabriele.pallino.ui.notes.continueLists
import com.gabriele.pallino.logic.extractTasks
import com.gabriele.pallino.logic.listItems
import com.gabriele.pallino.logic.noteTitleFrom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
    fun aQuoteStartingWithAKindIsACallout() {
        val blocks = parseBlocks("> [!WARNING]\n> Back up first\n\n> [!tip]\n\n> [!info] Read *this*\n> Body")
        assertEquals(listOf(Callout("WARNING"), Callout("TIP"), Callout("INFO", "Read *this*")), blocks.map { it.callout })
        assertEquals(listOf("Back up first", "", "Body"), blocks.map { it.text })
        // "+" and "-" make it fold, open or closed at first
        assertEquals(listOf('-', '+'), parseBlocks("> [!faq]- Why?\n> Because\n\n> [!todo]+\n> x").map { it.callout?.fold })
        // the title a note takes from its text skips the callout's mark
        assertEquals("Back up first", noteTitleFrom("> [!WARNING]\n> Back up first"))
        assertNull(parseBlocks("> [not a kind]\n> text").single().callout)
    }

    @Test
    fun linesOfTextRightUnderAQuoteArePartOfIt() {
        // on a phone the words go on the next line without ">"
        val blocks = parseBlocks("> [!NOTE]\nRemember the keys\nand the wallet\n\nAfter\n> quote\n- item")
        assertEquals("Remember the keys\nand the wallet", blocks[0].text)
        assertEquals(listOf(BlockKind.Quote, BlockKind.Paragraph, BlockKind.Quote, BlockKind.Bullet), blocks.map { it.kind })
        assertEquals("quote", blocks[2].text)
    }

    @Test
    fun enterInAQuoteGoesOnWithItsMark() {
        fun enter(text: String) = continueLists(TextFieldValue(text, TextRange(text.length)), TextFieldValue("$text\n", TextRange(text.length + 1))).text
        assertEquals("> [!NOTE]\n> ", enter("> [!NOTE]"))
        assertEquals("> a\n> ", enter("> a"))
        assertEquals(">> deep\n>> ", enter(">> deep"))
        // on an empty one the quote ends, with an empty line: what is written next is out of it
        assertEquals("> a\n\n", enter("> a\n> "))
        assertEquals(listOf(BlockKind.Quote, BlockKind.Paragraph), parseBlocks(enter("> a\n> ") + "after").map { it.kind })
    }

    @Test
    fun aCalloutLineStartsANewOneEvenRightUnderAQuote() {
        val blocks = parseBlocks("> [!NOTE]\n> keys\n> [!TIP] Water\n> bottles")
        assertEquals(listOf("NOTE", "TIP"), blocks.map { it.callout?.kind })
        assertEquals(listOf("keys", "bottles"), blocks.map { it.text })
    }

    @Test
    fun tasksFromQuotesAndNumberedItemsAreTheirWords() {
        val note = Note(NoteId("n"), sid(0), "Plan", "> [!NOTE]\n> Call Luca tomorrow\n1. Book the room tomorrow\n2) Pay rent friday")
        assertEquals(listOf("Call Luca", "Book the room", "Pay rent"), extractTasks(note, emptyList()).map { it.task.title })
    }

    @Test
    fun aListReadsEachLineOfAQuoteAsAnItem() {
        assertEquals(listOf("a" to 0, "b" to 0, "c" to 0), listItems("> a\n> b\n>> c").map { it.text to it.level })
        val list = Note(NoteId("l"), sid(0), "", "- one\n- two", type = NoteType.List)
        assertEquals(2, listItems(list.body).size)
    }
}
