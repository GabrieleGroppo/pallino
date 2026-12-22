package me.pallino.logic.notes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

private const val T = "| City | Days |\n| :-- | --: |\n| Rome | 3 |\n| Milan | 1 |"

/** A table written in its cells, its text staying Markdown: the same cases as the web's (tableEdit.test.ts). */
class TableEditTest {
    private fun rows(source: String): List<List<String>>? = tableOf(source)?.let { listOf(it.header) + it.rows }

    // ---- a cell ----

    @Test
    fun aCellChangesAloneItsRowLaidOutAsItWas() {
        assertEquals("|  Rome and Naples   | 3 |", withCell("|  Rome   | 3 |", 0, "Rome and Naples", 2))
        assertEquals("|  | x |", withCell("|  |  |", 1, "x", 2))
        assertEquals("|  | b |", withCell("| a | b |", 0, "", 2))
        assertEquals("| a |b|", withCell("||b|", 0, "a", 2))
        assertEquals("| two lines | b |", withCell("| a | b |", 0, " two\nlines ", 2))
    }

    @Test
    fun aCellIsThereEvenWhenItsRowWasShortOrWithoutItsOuterBars() {
        assertEquals("| a |  | c |", withCell("| a |", 2, "c", 3))
        assertEquals("|  | b |", withCell("a | b", 0, "", 2))
        // a cell past the header's isn't drawn, and stays
        assertEquals("| x | b | more |", withCell("| a | b | more |", 0, "x", 2))
    }

    @Test
    fun aBarATickOrADollarOnItsWayToBeClosedDontBreakTheRow() {
        assertEquals("| x\\|y | b |", withCell("| a | b |", 0, "x|y", 2))
        assertEquals("| `x|y` | b |", withCell("| a | b |", 0, "`x|y`", 2))
        val half = withCell("| a | b |", 0, "the `co", 2)
        assertEquals("| the \\`co | b |", half)
        assertEquals("the `co", cellWords(half, 0))
        assertEquals("| the `code` | b |", withCell(half, 0, "the `code`", 2))
        assertEquals("\$x", cellWords(withCell("| a | y$ |", 0, "\$x", 2), 0))
    }

    @Test
    fun aCellKnowsWhereItsCharactersAreInTheTextAndBack() {
        val line = "| a\\|b | the \\`co |  |"
        assertEquals(listOf(2, 3, 5, 6), (0..3).map { placeInLine(line, 0, it) })
        for (c in 0..2) for (i in 0..cellWords(line, c).length) assertEquals(c to i, placeInCell(line, placeInLine(line, c, i), 3))
        assertEquals(0 to 0, placeInCell(line, 0, 3))
        assertEquals(2 to 0, placeInCell(line, line.length, 3))
    }

    @Test
    fun aPlaceIsKnownInTheWholeTableAndBack() {
        for (r in 0..2) for (c in 0..1) assertEquals(TablePlace(r, c, 1), placeAt(T, placeInTable(T, TablePlace(r, c, 1))))
        assertEquals(TablePlace(0, 0, 0), placeAt(T, 0))
        assertEquals(TablePlace(2, 1, 1), placeAt(T, T.length))
        assertNull(placeAt(T, T.indexOf(":--")))
    }

    @Test
    fun whateverIsWrittenOneKeyAfterTheOtherTheRowKeepsItsCells() {
        val random = SeededRandom(3)
        val keys = listOf("a", "b", " ", "|", "`", "$", "\\", "*", "_", "5", "==", "[", "](x)", "\"", "è", "🙂")
        val kept = Regex("""\\([`$])""")
        fun plain(s: String) = kept.replace(s) { it.groupValues[1] }
        for (round in 0 until 150) {
            var line = "|  |  |  |"
            val want = arrayOf("", "", "")
            repeat(24) {
                val c = random(3)
                want[c] = (want[c] + keys[random(keys.size)]).trimStart()
                val others = List(3) { i -> cellWords(line, i) }
                line = withCell(line, c, want[c], 3)
                val where = "$round: ${want.toList()} in $line"
                assertEquals(where, 3, tableRow(line).size)
                // the others read as they did; this one as it is written, or with its "\" when nothing else can be
                for (i in 0..2) assertEquals(where, plain(if (i == c) want[c].trim() else others[i]), plain(cellWords(line, i)))
                for (i in 0..2) cellWords(line, i).length.let { n -> assertEquals(where, i to n, placeInCell(line, placeInLine(line, i, n), 3)) }
                if (random(6) == 0) want[c] = ""
            }
        }
    }

    // ---- rows and columns ----

    @Test
    fun rowsAndColumnsComeGoAndMoveTheLinesThatStayAsTheyWereWritten() {
        assertEquals("$T\n|  |  |", changeTable(T, TableChange.AddRow(3)))
        assertEquals("| City | Days |\n| :-- | --: |\n|  |  |\n| Rome | 3 |\n| Milan | 1 |", changeTable(T, TableChange.AddRow(1)))
        assertEquals("| City | Days |\n| :-- | --: |\n| Milan | 1 |", changeTable(T, TableChange.RemoveRow(1)))
        assertEquals(listOf(listOf("City", "Days"), listOf("Milan", "1"), listOf("Rome", "3")), rows(changeTable(T, TableChange.MoveRow(2, 1))))
        assertEquals("| City |  | Days |\n| :-- | --- | --: |\n| Rome |  | 3 |\n| Milan |  | 1 |", changeTable(T, TableChange.AddColumn(1)))
        assertEquals("| Days |\n| --: |\n| 3 |\n| 1 |", changeTable(T, TableChange.RemoveColumn(0)))
        assertEquals("| Days | City |\n| --: | :-- |\n| 3 | Rome |\n| 1 | Milan |", changeTable(T, TableChange.MoveColumn(0, 1)))
        assertEquals(listOf(ColumnAlign.Center, ColumnAlign.End), tableOf(changeTable(T, TableChange.Align(0, ColumnAlign.Center)))!!.aligns)
    }

    @Test
    fun aRowPutOverTheHeaderIsTheNewOneAndTheNextTakesItsPlaceWhenItGoes() {
        assertEquals(
            listOf(listOf("", ""), listOf("City", "Days"), listOf("Rome", "3"), listOf("Milan", "1")),
            rows(changeTable(T, TableChange.AddRow(0))),
        )
        assertEquals(listOf(listOf("Rome", "3"), listOf("Milan", "1")), rows(changeTable(T, TableChange.RemoveRow(0))))
        // shorter or longer than the header it takes the place of
        assertEquals(listOf(listOf("c", "")), rows(changeTable("| a | b |\n| - | - |\n| c |", TableChange.RemoveRow(0))))
        assertEquals(listOf(listOf("c", "d", "e")), rows(changeTable("| a | b |\n| - | - |\n| c | d | e |", TableChange.RemoveRow(0))))
    }

    @Test
    fun rowsAndColumnsAreNeverNone() {
        assertEquals("| a |\n| --- |", changeTable("| a |\n| --- |", TableChange.RemoveRow(0)))
        assertEquals("| a |\n| --- |", changeTable("| a |\n| --- |", TableChange.RemoveColumn(0)))
    }

    @Test
    fun thereAreAsManyAsWhatIsPastedNeeds() {
        assertEquals(
            listOf(listOf("City", "Days", ""), listOf("Rome", "3", ""), listOf("Milan", "2", "x"), listOf("", "4", "y|z")),
            rows(changeTable(T, TableChange.Fill(2, 1, listOf(listOf("2", "x"), listOf("4", "y|z"))))),
        )
    }

    @Test
    fun itStaysATableWhateverItsCellsHold() {
        val random = SeededRandom(5)
        val words = listOf("", "a", "\$x", "y$", "`c", "d`", "`e`", "\$f$", "g|h", "\\", "\\`", "**b**", "$1 $2", "|")
        for (round in 0 until 4000) {
            var t = "| a | b |\n| --- | --- |\n| c | d |"
            repeat(8) {
                val before = tableOf(t)!!
                val at = random(before.rows.size + 1)
                val column = random(before.header.size)
                t = changeTable(
                    t,
                    when (random(6)) {
                        0 -> TableChange.AddRow(at)
                        1 -> TableChange.MoveRow(at, random(before.rows.size + 1))
                        2 -> TableChange.MoveColumn(column, random(before.header.size))
                        3 -> if (before.header.size < 4) TableChange.AddColumn(column) else TableChange.RemoveColumn(column)
                        else -> TableChange.Fill(at, column, listOf(listOf(words[random(words.size)], words[random(words.size)])))
                    },
                )
                val after = tableOf(t)
                assertNotNull("$round: $t", after)
                assertEquals(t, t.split('\n').size, after!!.rows.size + 2)
            }
        }
    }

    // ---- what is pasted ----

    @Test
    fun whatIsPastedIsWordsASpreadsheetsCellsOrATable() {
        assertNull(pastedCells("two\nlines"))
        assertNull(pastedCells("a|b"))
        assertEquals(listOf(listOf("a", "b"), listOf("c", "")), pastedCells("a\tb\r\nc\t\r\n"))
        assertEquals(listOf(listOf("two\nlines", "say \"hi\""), listOf("\"a\" b", "c")), pastedCells("\"two\nlines\"\t\"say \"\"hi\"\"\"\n\"a\" b\tc"))
        assertEquals(listOf(listOf("City", "Days"), listOf("Rome", "3"), listOf("Milan", "1")), pastedCells(T))
    }
}
