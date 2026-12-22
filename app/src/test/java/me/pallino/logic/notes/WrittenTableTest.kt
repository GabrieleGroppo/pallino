package me.pallino.logic.notes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A table written in its cells, as the web's tests try it (tables.spec.ts), without a screen. */
class WrittenTableTest {
    private val table = "| City | Days |\n| --- | --- |\n| Rome | 3 |\n| Milan | 1 |"
    private val note = "Before\n\n$table\n\nAfter"

    /** The table the cursor of [t] is in. */
    private fun at(t: FormattedText): WrittenTable = tableWritten(t.text, t.start, t.end) ?: error("not in a table: $t")
    private fun open(text: String = note) = WrittenTable(text, text.indexOf(table), text.indexOf(table) + table.length)

    /** Where the cursor of [t] is: its row, column and the character of the cell's words. */
    private fun cell(t: FormattedText): Triple<Int, Int, Int> = at(t).cellAt(t.start)!!.let { Triple(it.r, it.c, it.at) }
    private fun inNote(rows: String) = "Before\n\n$rows\n\nAfter"

    @Test
    fun wordsGoInTheirCellAndTheOthersStay() {
        val t = open()
        val typed = t.write(2, 1, "10 days | nights", 16)
        assertEquals(note.replace("| 1 |", "| 10 days \\| nights |"), typed.text)
        assertEquals("10 days | nights", at(typed).words(2, 1))
        assertEquals(Triple(2, 1, 16), cell(typed))
        // spaces around the words aren't in the text, the cursor by the words
        val spaced = t.write(1, 0, " Rome  ", 7)
        assertEquals(note, spaced.text)
        assertEquals(Triple(1, 0, 4), cell(spaced))
        // selected in the cell, selected in the text
        val selected = t.write(1, 0, "The Rome", 4, 8)
        assertEquals("Rome", selected.text.substring(selected.start, selected.end))
        assertEquals(TablePlace(1, 0, 4) to 8, at(selected).selected(selected.start, selected.end))
    }

    @Test
    fun enterGoesDownAndMakesARowTabGoesOn() {
        val t = open()
        assertEquals(Triple(2, 1, 1), cell(t.enter(1, 1)))
        val row = t.enter(2, 1)
        assertEquals(inNote("$table\n|  |  |"), row.text)
        assertEquals(Triple(3, 1, 0), cell(row))
        // back, its words selected; none before the first
        val back = at(row).tab(3, 0, back = true)!!
        assertEquals("1", back.text.substring(back.start, back.end))
        assertNull(t.tab(0, 0, back = true))
        // Tab from the last cell makes a row
        val more = t.tab(2, 1)!!
        assertEquals(inNote("$table\n|  |  |"), more.text)
        assertEquals(Triple(3, 0, 0), cell(more))
    }

    @Test
    fun enterOnAnEmptyLastRowLeavesTheTable() {
        val row = open().enter(2, 0)
        val left = at(row).enter(3, 0)
        assertEquals(note, left.text)
        assertNull(tableWritten(left.text, left.start, left.end))
        assertEquals(note.indexOf("\n\nAfter") + 1, left.start)
        // at the end of the note, a line to write on
        val alone = WrittenTable("$table\n|  |  |", 0, table.length + 8).enter(3, 1)
        assertEquals("$table\n" to table.length + 1, alone.text to alone.start)
    }

    @Test
    fun backspaceTakesAnEmptyRowAndAnEmptyTable() {
        val row = open().enter(2, 0)
        val gone = at(row).backspace(3, 0)!!
        assertEquals(note, gone.text)
        assertEquals(Triple(2, 1, 1), cell(gone))
        assertNull(open().backspace(1, 0))
        assertNull(at(row).backspace(3, 1))
        val empty = "a\n|  |  |\n| --- | --- |\n|  |  |\nb"
        val none = WrittenTable(empty, 2, empty.length - 2).backspace(0, 0)!!
        assertEquals("a\n\nb" to 2, none.text to none.start)
    }

    @Test
    fun theArrowsGoThroughTheCellsAndOut() {
        val t = open()
        var here: FormattedText? = t.go(0, 0, 0)
        val seen = mutableListOf(cell(here!!).let { it.first to it.second })
        while (true) {
            here = at(here!!).let { w -> val (r, c) = cell(here!!); w.after(r, c) }
            val inside = tableWritten(here!!.text, here.start, here.end) ?: break
            seen += inside.cellAt(here.start)!!.let { it.r to it.c }
        }
        assertEquals(listOf(0 to 0, 0 to 1, 1 to 0, 1 to 1, 2 to 0, 2 to 1), seen)
        assertEquals(t.end + 1, here!!.start)
        assertEquals(Triple(2, 0, 5), cell(t.before(2, 1)!!))
        assertEquals("Before\n".length, t.before(0, 0)!!.start)
        // nothing over or under: → and ← stay, ↑ and ↓ make a line
        val alone = WrittenTable(table, 0, table.length)
        assertNull(alone.before(0, 0))
        assertNull(alone.after(2, 1))
        assertEquals(FormattedText("\n$table", 0), alone.up(0, 0, 0))
        assertEquals(FormattedText("$table\n", table.length + 1), alone.down(2, 0, 0))
        assertEquals(Triple(1, 0, 3), cell(alone.up(2, 0, 3)))
    }

    @Test
    fun rowsAndColumnsComeGoAndMove() {
        val t = open()
        assertEquals(inNote("| City |  | Days |\n| --- | --- | --- |\n| Rome |  | 3 |\n| Milan |  | 1 |"), t.change(TableChange.AddColumn(1), 1, 1).text)
        assertEquals(inNote("| Days | City |\n| --- | --- |\n| 3 | Rome |\n| 1 | Milan |"), t.change(TableChange.MoveColumn(1, 0), 1, 0).text)
        val moved = t.change(TableChange.MoveRow(1, 2), 2, 0)
        assertEquals(inNote("| City | Days |\n| --- | --- |\n| Milan | 1 |\n| Rome | 3 |"), moved.text)
        assertEquals(Triple(2, 0, 4), cell(moved))
        assertEquals("Before\n\n\n\nAfter", t.remove().text)
    }

    @Test
    fun aSpreadsheetsCellsGoOverTheOnesTheyFallOn() {
        val filled = open().paste(2, 1, "2\tNorth\n9\tSouth\n")!!
        assertEquals(inNote("| City | Days |  |\n| --- | --- | --- |\n| Rome | 3 |  |\n| Milan | 2 | North |\n|  | 9 | South |"), filled.text)
        assertEquals(Triple(3, 2, 5), cell(filled))
        assertNull(open().paste(2, 1, "two\nlines"))
    }

    @Test
    fun theTableWrittenIsTheOneWithTheCursorInACell() {
        val rome = note.indexOf("Rome")
        assertEquals(note.indexOf(table), tableWritten(note, rome, rome + 4)!!.start)
        assertNull(tableWritten(note, 2, 2))
        assertNull(tableWritten(note, note.indexOf("---"), note.indexOf("---")))
        // words of two cells aren't in one
        assertNull(tableWritten(note, rome, note.indexOf("Milan")))
        // one in a code block is code
        val code = "```\n$table\n```"
        assertNull(tableWritten(code, code.indexOf("Rome"), code.indexOf("Rome")))
        // two tables one after the other, and a line with a "|" over one
        val two = "a | b\n$table\n\n$table"
        assertEquals(6, tableWritten(two, two.indexOf("Rome"), two.indexOf("Rome"))!!.start)
        assertEquals(two.lastIndexOf(table), tableWritten(two, two.lastIndexOf("Rome"), two.lastIndexOf("Rome"))!!.start)
    }

    @Test
    fun theBarInACellMarksItsWordsAndPutsBlocksUnderTheTable() {
        val rome = note.indexOf("Rome")
        fun done(command: FormatCommand) = formatNote(note, rome, rome + 4, command)
        assertEquals(note.replace("Rome", "**Rome**"), done(FormatCommand.Mark(FormatMark.Bold)).text)
        assertEquals(FormattedText(note, rome, rome + 4), done(FormatCommand.Line(LineKind.H1)))
        assertEquals(FormattedText(note, rome, rome + 4), done(FormatCommand.Indent(more = true)))
        val code = done(FormatCommand.Block(FormatBlock.Code))
        assertEquals("Before\n\n$table\n\n```\n\n```\n\nAfter", code.text)
        assertEquals(code.text.indexOf("```") + 4, code.start)
        val end = formatNote(table, 2, 2, FormatCommand.Insert("![](img/a.webp)"))
        assertEquals("$table\n\n![](img/a.webp)\n", end.text)
    }

    @Test
    fun aBlockOfSlashTakesThePlaceOfWhatWasTyped() {
        fun chosen(before: String, typed: String, block: SlashBlock, after: String = ""): FormattedText {
            val text = before + typed + after
            return slashChosen(text, before.length, before.length + typed.length, block.command)
        }
        assertEquals(FormattedText("# Title", 7), chosen("Title", "/h1", SlashBlock.Heading1))
        assertEquals(FormattedText("- [ ] ", 6), chosen("", "/todo", SlashBlock.Todo))
        // a line that is one already stays one
        assertEquals("- milk ", chosen("- milk ", "/bul", SlashBlock.Bullet).text)
        val table = chosen("", "/table", SlashBlock.Table)
        assertEquals("Column", table.text.substring(table.start, table.end))
        assertNotNull(tableWritten(table.text, table.start, table.end))
        assertEquals("```\nSome words \n```\n", chosen("Some words ", "/code", SlashBlock.Code).text)
    }

    @Test
    fun whateverIsWrittenTheTableStaysOne() {
        val words = listOf("a", "|", "`", "$", "\\", "**b**", "x | y", "`p|q`", "\$a|b\$", " ", "", "è 😀", "-", "---", ":-:")
        repeat(200) { seed ->
            val random = SeededRandom(seed + 1L)
            var t = open().go(random(3), random(2))
            repeat(40) { step ->
                val w = at(t)
                val (r, c, k) = w.cellAt(t.start)!!
                val said = "seed $seed step $step: ${t.text}"
                assertEquals(said, w.columns, w.aligns.size)
                (0 until w.rows).forEach { i -> (0 until w.columns).forEach { j -> w.words(i, j) } }
                val next = when (random(12)) {
                    0 -> w.enter(r, c)
                    1 -> w.tab(r, c, back = random(2) == 0)
                    2 -> w.backspace(r, c)
                    3 -> w.before(r, c)
                    4 -> w.after(r, c)
                    5 -> if (w.columns < 5) w.change(TableChange.AddColumn(random(w.columns + 1)), r, c) else w.change(TableChange.RemoveColumn(c), r, 0)
                    6 -> if (w.rows > 1) w.change(TableChange.MoveRow(r, random(w.rows)), r, c) else null
                    7 -> w.change(TableChange.Align(c, ColumnAlign.entries[random(3)]), r, c)
                    else -> {
                        val old = w.words(r, c)
                        val put = words[random(words.size)]
                        val at = minOf(k, old.length)
                        val now = old.substring(0, at) + put + old.substring(at)
                        w.write(r, c, now, at + put.length).also { x ->
                            // the others are as they were, and what was typed can be read in its cell
                            val then = at(x)
                            assertEquals(said, w.rows to w.columns, then.rows to then.columns)
                            (0 until w.rows).forEach { i ->
                                (0 until w.columns).forEach { j -> if (i != r || j != c) assertEquals("$said, wrote $now", w.words(i, j), then.words(i, j)) }
                            }
                            assertEquals("$said, wrote $now", now.trim().replace("\\", ""), then.words(r, c).replace("\\", ""))
                        }
                    }
                }
                // out of the table, or the table gone: back in one
                if (next != null) t = if (tableWritten(next.text, next.start, next.end) != null) next else open().go(random(3), random(2))
                assertTrue(said, t.start <= t.end && t.end <= t.text.length)
            }
        }
    }
}
