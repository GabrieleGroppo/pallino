package com.gabriele.pallino.logic.notes

import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.NoteType
import com.gabriele.pallino.data.sid
import com.gabriele.pallino.logic.extractTasks
import com.gabriele.pallino.logic.listItems
import com.gabriele.pallino.logic.noteTitleFrom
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
    fun aQuoteStartingWithAnAlertIsThatAlert() {
        val blocks = parseBlocks("> [!WARNING]\n> Back up first\n\n> [!tip]\n\n> [!OTHER]\n> text")
        assertEquals(listOf("WARNING", "TIP", ""), blocks.map { it.marker })
        assertEquals(listOf("Back up first", "", "[!OTHER]\ntext"), blocks.map { it.text })
        // the title a note takes from its text skips the alert's mark
        assertEquals("Back up first", noteTitleFrom("> [!WARNING]\n> Back up first"))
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
