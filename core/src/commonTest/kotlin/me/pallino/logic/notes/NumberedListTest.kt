package me.pallino.logic.notes

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NumberedListTest {
    /** [text] with the list at line [at] counting from [start]. */
    private fun counted(text: String, at: Int, start: Int): String {
        val lines = text.split('\n')
        val out = lines.toMutableList()
        for (c in renumbered(lines::get, numberedList(lines::get, lines.size, at), start)) out[c.line] = lines[c.line].replaceRange(c.from, c.to, c.insert)
        return out.joinToString("\n")
    }

    private fun read(line: String) = numberedItem(line)?.let { "${it.lead}|${it.number}|${it.from}..${it.to}|${it.delimiter}" }

    @Test fun anItemIsItsIndentAndQuoteMarksItsNumberAndItsDelimiter() {
        assertEquals("|3|0..1|.", read("3. Three"))
        assertEquals("  |12|2..4|)", read("  12) x"))
        assertEquals("> |1|2..3|.", read("> 1. In a quote"))
        assertEquals("|123456789|0..9|.", read("123456789."))
        for (line in listOf("", "1", "1.5 litres", "- one", "1.x", "1234567890. too long", "a 1. b", "١. arabic digits", ">")) assertNull(read(line), line)
    }

    @Test fun theAdjacentItemsAtOneLevelCountOnFromTheFirst() {
        assertEquals("1. One\n2. Two\n3. New\n4. Three", counted("1. One\n3. Two\n2. New\n4. Three", 0, 1))
        assertEquals("1. One\n2. Three", counted("1. One\n3. Three", 1, 1))
        assertEquals("4. Four\n5. Five", counted("4. Four\n9. Five", 1, 4))
        assertEquals("9. a\n10. b\n11. c", counted("9. a\n9. b\n9. c", 2, 9))
    }

    @Test fun aListAfterABlankLineAParagraphOrAnotherLevelIsLeftAlone() {
        assertEquals("1. A\n2. B\n\n7. Other", counted("1. A\n2. B\n\n7. Other", 0, 1))
        assertEquals("1. A\nWords\n5. B", counted("1. A\nWords\n5. B", 0, 1))
        // a nested list is its own, and doesn't break its parent's
        assertEquals("1. A\n   1. a\n   5. b\n2. B", counted("1. A\n   1. a\n   5. b\n3. B", 0, 1))
        assertEquals("1. A\n   1. a\n   2. b\n3. B", counted("1. A\n   1. a\n   5. b\n3. B", 2, 1))
        assertEquals("1. A\n5) B", counted("1. A\n5) B", 0, 1))
    }

    @Test fun aLineThatIsNoItemHasNoList() = assertEquals(emptyList<Int>(), numberedList({ "words" }, 3, 1))
}
