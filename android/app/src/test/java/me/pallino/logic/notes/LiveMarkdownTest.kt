package me.pallino.logic.notes

import me.pallino.logic.notes.LiveMarkdown.EmbedKind
import me.pallino.logic.notes.LiveMarkdown.Kind
import me.pallino.logic.notes.LiveMarkdown.Look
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
        assertEquals("under, strong, both", shown("_under_, __strong__, ***both***"))
        // what isn't CommonMark stays as it was written
        "~~struck~~, ==marked==, \$x^2\$".let { assertEquals(it, shown(it)) }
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
    fun codeStaysAsWritten() {
        val text = "```kotlin\nval a = **b**\n```\n| a | b |"
        val live = LiveMarkdown.of(text)
        assertEquals(text, live.shown)
        assertEquals(listOf(Kind.Fence, Kind.Code, Kind.Fence), live.lines.map { it.kind })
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

    private val picture = "![A \\[b\\]](img/${"ab".repeat(32)}.webp) <!-- pallino: width=40% -->"

    @Test
    fun aPictureIsDrawnWholeEvenOnTheCursorsLine() {
        val text = "one\n$picture\ntwo"
        val live = LiveMarkdown.of(text, revealed = 1..1, room = { 3 })
        val e = live.embeds.single()
        assertEquals(EmbedKind.Picture, e.kind)
        assertTrue(e.drawn)
        assertEquals(40, e.width)
        assertEquals("one\n\u2007\n\u2007\n\u2007\ntwo", live.shown)
        assertEquals("one\n![new \\[words\\]](img/${"ab".repeat(32)}.webp) <!-- pallino: width=40% -->\ntwo", withCaption(text, e.start, "new [words]"))
        // Backspace at the start of the line under it leaves the text, and says which picture it was by
        val back = text.removeRange(e.end, e.end + 1)
        assertEquals(text to e.end + 1, live.keptWhole(text, back, e.end))
        assertEquals(e, live.pictureBy(e.end))
        // the cursor stays off its line; in code such a line is code
        assertEquals(text to e.end + 1, caretOffTaskLines(text, 8))
        assertEquals(null, caretOffTaskLines("```\n$picture\n```", 8))
    }


    @Test
    fun aLinkIsWhereItsWordsAre() {
        val text = "see [the docs](https://x.org) or https://y.org\n[a](https://z.org)"
        val live = LiveMarkdown.of(text, revealed = 1..1)
        assertEquals("https://x.org", live.linkAt(text.indexOf("docs")))
        assertEquals("https://y.org", live.linkAt(text.indexOf("y.org")))
        assertEquals(null, live.linkAt(1))
        // on the line being written a tap puts the cursor there
        assertEquals(null, live.linkAt(text.indexOf("[a]") + 1))
    }

    @Test
    fun tablesFormulasAndCalloutsAreTheTextTheyWere() {
        val text = "| a | b |\n| - | - |\n| 1 | 2 |\n$$\nx^2\n$$"
        assertEquals(text, shown(text))
        assertTrue(parseBlocks(text).all { it.kind == BlockKind.Paragraph })
        assertEquals(listOf(Kind.Quote, Kind.Quote), LiveMarkdown.of("> [!TIP]\n> words").lines.map { it.kind })
    }

    /** All that is read of a text, to compare two readings of it. */
    private fun all(l: LiveMarkdown) = listOf(l.shown, l.spans, l.lines, l.embeds, (0..l.text.length).map(l::linkAt), (0..l.text.length).map { l.toShown(it) }, (0..l.shown.length).map { l.toWritten(it) })

    /** [text] read with nothing kept of the one before. */
    private fun anew(text: String, revealed: IntRange?) = LiveMarkdown.of("").let { LiveMarkdown.of(text, revealed) }

    @Test
    fun aKeyThatChangesOneLineReadsTheOthersAsTheyAre() {
        val pick = SeededRandom(7)
        val pieces = listOf("a", " ", "**", "*", "`", "$", "[a]", "[a]: https://a.b", "](", "\n", "\n\n", "- ", "> ", "#t ", "|", "$$", "```", "<!--", "-->", "**[a](https://b.c)**")
        var text = "one **two** [a] and `c`\n- *x* \$y\$\n> ==z== [a]\n\n[a]: https://a.b"
        repeat(400) { n ->
            val from = pick(text.length + 1)
            val to = minOf(text.length, from + if (pick(3) == 0) pick(6) else 0)
            text = text.replaceRange(from, to, if (to > from) "" else pieces[pick(pieces.size)])
            val line = LiveMarkdown.lineOf(text, from).let { it..it }.takeIf { pick(4) > 0 }
            val kept = all(LiveMarkdown.of(text, line))
            assertEquals("key $n of $text", all(anew(text, line)), kept)
            LiveMarkdown.of(text, line)
        }
    }

    @Test
    fun aKeyInALongNoteCostsFarLessThanReadingItAll() {
        val text = heavyProse(150)
        val at = text.length / 2
        LiveMarkdown.of(text)
        fun ms(f: () -> Unit) = System.nanoTime().let { t -> f(); (System.nanoTime() - t) / 1e6 }
        // the best of a few: a pause of the machine only adds time
        val whole = (1..5).minOf { LiveMarkdown.of(""); ms { LiveMarkdown.of(text + "\n".repeat(it)) } }
        val key = (1..9).minOf { ms { LiveMarkdown.of(text.replaceRange(at, at, "a".repeat(it))) } }
        assertTrue("a key took $key ms, the whole note $whole ms", key * 2 < whole)
    }
}
