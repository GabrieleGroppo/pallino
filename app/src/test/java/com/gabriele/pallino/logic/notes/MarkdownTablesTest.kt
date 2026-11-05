package com.gabriele.pallino.logic.notes

import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.sid
import com.gabriele.pallino.logic.extractTasks
import com.gabriele.pallino.logic.listItems
import com.gabriele.pallino.logic.mergeNotes
import com.gabriele.pallino.logic.noteTags
import com.gabriele.pallino.logic.noteTitleFrom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MarkdownTablesTest {
    private val text = "Budget\n| Item | Cost | Who |\n| :--- | ---: | :-: |\n| Room | 120 € | Luca |\n| Food \\| drinks | 80 € |\n\nAfter"

    @Test
    fun aHeaderTheDashesAndTheRowsAreATable() {
        val blocks = parseBlocks(text)
        assertEquals(listOf(BlockKind.Paragraph, BlockKind.Table, BlockKind.Paragraph), blocks.map { it.kind })
        val table = blocks[1].table!!
        assertEquals(listOf("Item", "Cost", "Who"), table.header)
        assertEquals(listOf(ColumnAlign.Start, ColumnAlign.End, ColumnAlign.Center), table.aligns)
        // "\|" is in the cell; a row short of cells has them empty
        assertEquals(listOf(listOf("Room", "120 €", "Luca"), listOf("Food | drinks", "80 €", "")), table.rows)
        assertEquals(1, blocks[1].line)
        assertEquals(6, blocks[2].line)
        assertEquals("Item · Cost · Who\nRoom · 120 € · Luca\nFood | drinks · 80 € · ", blocks[1].text)
    }

    @Test
    fun withoutItsLineOfDashesItIsNoTable() {
        assertEquals(listOf(BlockKind.Paragraph, BlockKind.Paragraph), parseBlocks("a | b\nc | d").map { it.kind })
        // dashes for another number of columns, or a "---" alone (a rule), don't make one
        assertEquals(listOf(BlockKind.Paragraph, BlockKind.Paragraph), parseBlocks("a | b\n|---|").map { it.kind })
        assertEquals(listOf(BlockKind.Paragraph, BlockKind.Rule), parseBlocks("| a |\n---").map { it.kind })
        // a "|" in code isn't a column
        assertEquals(listOf("`a|b`", "c"), parseBlocks("| `a|b` | c |\n|---|---|").single().table!!.header)
        // in a code block a table is code
        assertEquals(BlockKind.Code, parseBlocks("```\n| a |\n|---|\n```").single().kind)
        assertNull(parseBlocks("| a |\n|---|").single().table?.rows?.firstOrNull())
    }

    @Test
    fun aTableIsNeitherTitleNorTasksButItsTagsCount() {
        assertEquals("After", noteTitleFrom("| Item |\n|---|\n| Room |\n\nAfter"))
        val note = Note(NoteId("n"), sid(0), "Plan", "| Task | When |\n|---|---|\n| Call Luca | tomorrow |\n- [ ] Book the room")
        assertEquals(listOf("Book the room"), extractTasks(note, emptyList()).map { it.task.title })
        assertEquals(listOf("venue"), noteTags("| #venue | x |\n|---|---|"))
    }

    @Test
    fun mergingKeepsTheOtherNotesTableWhole() {
        val keep = Note(NoteId("k"), sid(0), "A", "| x |")
        val other = Note(NoteId("o"), sid(0), "B", "| A | B |\n|---|---|\n| x |")
        assertEquals("| x |\n\n## B\n| A | B |\n|---|---|\n| x |", mergeNotes(keep, other).body)
        // a list reads each line as an item
        assertEquals(2, listItems("| a |\n|---|").size)
    }
}
