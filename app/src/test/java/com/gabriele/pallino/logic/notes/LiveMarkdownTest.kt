package com.gabriele.pallino.logic.notes

import com.gabriele.pallino.logic.notes.LiveMarkdown.Kind
import com.gabriele.pallino.logic.notes.LiveMarkdown.Look
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveMarkdownTest {
    private fun shown(text: String, revealed: IntRange? = null) = LiveMarkdown.of(text, revealed).shown

    private fun looks(live: LiveMarkdown, look: Look) =
        live.spans.filter { it.look == look }.map { live.text.substring(it.start, it.end) }

    @Test
    fun stylesLoseTheirMarks() {
        assertEquals("a bold, italic and code", shown("a **bold**, *italic* and `code`"))
        val live = LiveMarkdown.of("a **bold**, *italic* and `code`")
        assertEquals(listOf("bold"), looks(live, Look.Bold))
        assertEquals(listOf("italic"), looks(live, Look.Italic))
        assertEquals(listOf("code"), looks(live, Look.Code))
        assertEquals("struck, marked, under, both", shown("~~struck~~, ==marked==, _under_, ***both***"))
    }

    @Test
    fun styleInStyleAndInLinkWords() {
        val live = LiveMarkdown.of("**bold *and italic***, see [the **docs**](https://x.org \"t\")")
        assertEquals("bold and italic, see the docs", live.shown)
        assertEquals(listOf("the **docs**"), looks(live, Look.Link))
        assertTrue("docs" in looks(live, Look.Bold))
    }

    @Test
    fun linesShowWhatTheyAre() {
        val live = LiveMarkdown.of("# Title ##\n- milk\n  - [ ] eggs\n- [x] done\n> quote\n---\n1. one")
        assertEquals("Title\n• milk\n    eggs\n  done\n  quote\n\n1. one", live.shown)
        assertEquals(listOf(Kind.H1, Kind.Todo, Kind.Todo, Kind.Quote, Kind.Rule), live.lines.map { it.kind })
        assertEquals(listOf(false, true), live.lines.filter { it.kind == Kind.Todo }.map { it.done })
        assertEquals(listOf("done"), looks(live, Look.Done))
    }

    @Test
    fun revealedLinesKeepTheirMarksFaint() {
        val live = LiveMarkdown.of("# Title\n**bold** and [a](https://x.org)\n- [ ] todo", revealed = 0..1)
        assertEquals("# Title\n**bold** and [a](https://x.org)\n  todo", live.shown)
        assertEquals(listOf("# ", "**", "**", "[", "](https://x.org)"), looks(live, Look.Mark))
        assertEquals(listOf(true, false), live.lines.map { it.revealed })
    }

    @Test
    fun codeAndTablesStayAsWritten() {
        val text = "```kotlin\nval a = **b**\n```\n| a | *b* |\n$**x**$"
        val live = LiveMarkdown.of(text)
        assertEquals(text, live.shown)
        assertEquals(listOf(Kind.Fence, Kind.Code, Kind.Fence, Kind.Table), live.lines.map { it.kind })
    }

    @Test
    fun aPlaceMapsBothWays() {
        val text = "a **b** c\n- [ ] x\n[w](https://x.org)!"
        val live = LiveMarkdown.of(text)
        // every place of the written text is somewhere in the drawing, in order, and comes back from there
        var before = 0
        for (o in 0..text.length) {
            val s = live.toShown(o)
            assertTrue(s in before..live.shown.length)
            before = s
        }
        for (t in 0..live.shown.length) {
            val o = live.toWritten(t)
            assertTrue(o in 0..text.length)
            assertEquals(t, live.toShown(o))
        }
        // a tap just before a bold word writes in it, one after it after its closing marks
        assertEquals(4, live.toWritten(2))
        assertEquals(7, live.toWritten(3))
    }

    @Test
    fun lineOfCountsLineEnds() {
        assertEquals(0, LiveMarkdown.lineOf("ab\ncd", 2))
        assertEquals(1, LiveMarkdown.lineOf("ab\ncd", 3))
        assertEquals(1, LiveMarkdown.lineOf("ab\ncd", 99))
    }
}
