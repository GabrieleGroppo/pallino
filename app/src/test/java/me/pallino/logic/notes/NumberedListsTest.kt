package me.pallino.logic.notes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Numbered lists that count on: the same cases as the web's (numberedLists.test.ts). */
class NumberedListsTest {
    /** [text] with the list at line [at] counting from [start]. */
    private fun counted(text: String, at: Int, start: Int): String {
        val lines = text.split('\n').toMutableList()
        renumbered(lines, numberedList(lines, at).orEmpty(), start).forEach { lines[it.line] = lines[it.line].replaceRange(it.from, it.to, it.insert) }
        return lines.joinToString("\n")
    }

    @Test
    fun anItemHasItsIndentAndQuoteMarksItsNumberAndItsDelimiter() {
        numberedItem("3. Three")!!.let { assertEquals(listOf("", 3, 0, 1, '.'), listOf(it.lead, it.number, it.from, it.to, it.delim)) }
        numberedItem("  12) x")!!.let { assertEquals(listOf("  ", 12, 2, 4, ')'), listOf(it.lead, it.number, it.from, it.to, it.delim)) }
        assertEquals("> ", numberedItem("> 1. In a quote")?.lead)
        assertNull(numberedItem("1.5 litres"))
        assertNull(numberedItem("- one"))
    }

    @Test
    fun theAdjacentItemsAtOneLevelCountOnFromTheFirst() {
        assertEquals("1. One\n2. Two\n3. New\n4. Three", counted("1. One\n3. Two\n2. New\n4. Three", 0, 1))
        assertEquals("1. One\n2. Three", counted("1. One\n3. Three", 1, 1))
        assertEquals("4. Four\n5. Five", counted("4. Four\n9. Five", 1, 4))
    }

    @Test
    fun aListAfterABlankLineAParagraphOrAnotherLevelIsLeftAlone() {
        assertEquals("1. A\n2. B\n\n7. Other", counted("1. A\n2. B\n\n7. Other", 0, 1))
        assertEquals("1. A\nWords\n5. B", counted("1. A\nWords\n5. B", 0, 1))
        // a nested list is its own, and doesn't break its parent's
        assertEquals("1. A\n   1. a\n   5. b\n2. B", counted("1. A\n   1. a\n   5. b\n3. B", 0, 1))
        assertEquals("1. A\n   1. a\n   2. b\n3. B", counted("1. A\n   1. a\n   5. b\n3. B", 2, 1))
        // another delimiter is another list
        assertEquals("1. A\n5) B", counted("1. A\n5) B", 0, 1))
    }

    @Test
    fun itCountsInAQuoteOrACalloutToo() {
        assertEquals("> [!NOTE]\n> 1. A\n> 2. B", counted("> [!NOTE]\n> 1. A\n> 4. B", 1, 1))
    }
}
