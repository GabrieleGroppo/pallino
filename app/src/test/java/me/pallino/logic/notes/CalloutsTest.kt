package me.pallino.logic.notes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Where a note's callouts are in its text, for the editor: as the preview reads them (MarkdownQuotesTest). */
class CalloutsTest {
    private fun boxes(text: String) = calloutsIn(text.split('\n'), fencedLines(text, openEnded = true))

    @Test
    fun aCalloutIsItsHeadAndTheQuotedLinesUnderIt() {
        val text = "Before\n> [!TIP]- Plan\n> First\n>\n> Second\nAfter"
        assertEquals(listOf(CalloutBox(1, 4, "TIP", "Plan", '-', 10)), boxes(text))
        assertEquals(listOf(CalloutBox(0, 0, "NOTE", "", null, 9)), boxes("> [!note]"))
    }

    @Test
    fun aHeadStartsANewOneAndAPlainQuoteIsNone() {
        assertEquals(listOf(0..1, 2..3), boxes("> [!NOTE]\n> a\n> [!TIP]\n> b").map { it.from..it.to })
        assertEquals(emptyList<CalloutBox>(), boxes("> a\n> b\n\n> [c]"))
        assertEquals("in code nothing is one", emptyList<CalloutBox>(), boxes("```\n> [!NOTE]\n> a\n```"))
    }

    @Test
    fun theOneAroundALineIsFoundFromThere() {
        val lines = "x\n> [!NOTE] a\n> b\n> c\n\n> d\n```\n> [!TIP]\n```".split('\n')
        val all = calloutsIn(lines, fencedLines(lines.joinToString("\n"), openEnded = true))
        lines.indices.forEach { n -> assertEquals("line $n", all.firstOrNull { n in it.from..it.to }, calloutAt(lines, n)) }
        assertNull(calloutAt(lines, 99))
    }

    @Test
    fun theOneAroundALineIsTheSameInAnyText() {
        val random = SeededRandom(5)
        val pieces = listOf("> [!NOTE]", "> [!TIP]- a", "> b", ">", "c", "", ">> d", "```", "$$", "- e")
        repeat(4_000) {
            val lines = List(1 + random(9)) { pieces[random(pieces.size)] }
            val all = calloutsIn(lines, fencedLines(lines.joinToString("\n"), openEnded = true))
            lines.indices.forEach { n -> assertEquals("line $n of $lines", all.firstOrNull { n in it.from..it.to }, calloutAt(lines, n)) }
        }
    }
}
