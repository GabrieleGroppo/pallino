package me.pallino.logic.notes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** "/" while a note is written: the same cases as the web's (slash.test.ts). */
class SlashTest {
    private fun labels(q: String) = slashChoices(SlashBlock.entries, q).map { it.label }

    @Test
    fun itIsAtTheStartOfALineOrAfterASpace() {
        assertEquals(Slash(0, ""), slashAt("/"))
        assertEquals(Slash(6, "ta"), slashAt("- [ ] /ta"))
        assertEquals(Slash(6, "heading 2"), slashAt("words /heading 2"))
        listOf("and/or", "https://", "a / b c", "/usr/", "1 / ", "").forEach { assertNull(it, slashAt(it)) }
    }

    @Test
    fun aLongLineSaysTheSame() {
        val words = "word ".repeat(400)
        assertEquals(Slash(words.length, "tab"), slashAt("$words/tab"))
        assertNull(slashAt("x".repeat(500) + "/tab"))
        // a "/" in the middle of a word, right where the reading of a long line starts
        assertNull(slashAt("x".repeat(500) + "/" + "a".repeat(79)))
    }

    @Test
    fun itFiltersByNameInEnglishAndInItalian() {
        assertEquals(13, labels("").size)
        assertEquals(listOf("Table"), labels("tab"))
        assertEquals(listOf("Heading 2"), labels("h2"))
        assertEquals(listOf("Heading 2"), labels("heading2"))
        assertEquals(listOf("Heading 3"), labels("titolo 3"))
        assertEquals(listOf("To-do list"), labels("todo"))
        assertEquals(listOf("To-do list", "Bulleted list", "Numbered list"), labels("elenco"))
        assertEquals(listOf("Formula"), labels("math"))
        assertEquals(emptyList<String>(), labels("zzz"))
    }
}
