package me.pallino.logic.notes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** "/" while a note is written: where it opens the list, what filters it, what a choice leaves (the web's slash.test.ts). */
class SlashBlocksTest {
    private fun query(text: String) = slashAt(text, text.length)?.query
    private fun found(q: String) = slashChoices(SlashBlock.entries, q, { it.label }, { it.names })

    @Test
    fun itOpensAtALinesStartOrAfterASpace() {
        assertEquals("", query("/"))
        assertEquals("tab", query("one\n/tab"))
        assertEquals("heading 1", query("words /heading 1"))
        assertNull(query("and/or"))
        assertNull(query("https://x"))
        assertNull(query("/  words"))
        assertNull(query("```\n/tab"))
    }

    @Test
    fun itFindsByLabelThenByOtherNamesInItalianToo() {
        assertEquals(SlashBlock.entries.toList(), found(""))
        assertEquals(listOf(SlashBlock.Table), found("tabella"))
        assertEquals(SlashBlock.H1, found("h1").single())
        assertEquals(SlashBlock.Todo, found("todo").first())
        assertEquals(SlashBlock.Quote, found("citàzione").single())
        assertEquals(emptyList<SlashBlock>(), found("zzz"))
    }

    @Test
    fun aChoiceMakesTheLineThatBlock() {
        fun chosen(text: String, b: SlashBlock) = slashDone(text, slashAt(text, text.length)!!, text.length, b.command)
        assertEquals("one\n## ", chosen("one\n/h2", SlashBlock.H2).text)
        assertEquals("- milk ", chosen("milk /bul", SlashBlock.Bullet).text)
        // what the line is already, it stays
        assertEquals("# Title ", chosen("# Title /h1", SlashBlock.H1).text)
        val code = chosen("/code", SlashBlock.Code)
        assertEquals("```\n\n```", code.text.trimEnd())
        assertEquals(4, code.start)
    }
}
