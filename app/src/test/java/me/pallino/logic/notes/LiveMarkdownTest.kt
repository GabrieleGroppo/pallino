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

    private val all: (LiveMarkdown.Embed) -> Int = { if (it.block) 2 else 1 }

    @Test
    fun blocksAndFormulasAreDrawnWholeOnTheRoomKept() {
        val text = "Area \$x^2\$ here.\n```kotlin\nval a = 1\n```\n| a | b |\n| - | - |\n| 1 | 2 |\n$$\n\\int f\n$$\nEnd"
        val live = LiveMarkdown.of(text, room = all)
        val k = LiveMarkdown.KEPT
        assertEquals("Area $k here.\n$k\n$k\n$k\n$k\n$k\n$k\nEnd", live.shown)
        assertEquals(
            listOf(EmbedKind.Formula, EmbedKind.Code, EmbedKind.Table, EmbedKind.Math),
            live.embeds.map { it.kind },
        )
        assertEquals(listOf("x^2", "val a = 1", "| a | b |\n| - | - |\n| 1 | 2 |", "\\int f"), live.embeds.map { it.source })
        assertTrue(live.embeds.all { it.drawn })
        // no place inside: before it or after it
        val code = live.embeds[1]
        assertEquals(code.end, live.toWritten(live.shownRange(code).first + 1))
        assertEquals(code.start, live.toWritten(live.shownRange(code).first))
    }

    @Test
    fun whatTheCursorIsOnOrHasNoRoomStaysAsWritten() {
        val text = "a \$x\$ b\n```mermaid\ngraph TD\n```\n```\nopen"
        // the selection takes in the formula; the open code block is being written
        val live = LiveMarkdown.of(text, revealed = 0..0, room = all, touching = 3..5)
        assertEquals(listOf(EmbedKind.Formula, EmbedKind.Diagram), live.embeds.map { it.kind })
        assertEquals(listOf(false, true), live.embeds.map { it.drawn })
        assertTrue(live.shown.startsWith("a \$x\$ b\n"))
        // on its line, right after it or further: drawn, whole
        assertTrue(LiveMarkdown.of(text, revealed = 0..0, room = all, touching = 5..5).embeds[0].drawn)
        assertTrue(LiveMarkdown.of(text, revealed = 0..0, room = all, touching = 7..7).embeds[0].drawn)
        assertTrue(live.shown.endsWith("```\nopen"))
        // no room: as written
        assertTrue(LiveMarkdown.of(text, room = { 0 }).embeds.none { it.drawn })
    }

    @Test
    fun aKeyTakingAwayACharacterKeepsWhatIsDrawnWhole() {
        val text = "a \$x\$ b\n```\ncode\n```\nnext"
        val live = LiveMarkdown.of(text, room = all)
        // Backspace after the formula takes all of it
        val f = live.embeds[0]
        assertEquals("a  b\n```\ncode\n```\nnext" to 2, live.keptWhole(text, text.removeRange(f.end - 1, f.end), f.end - 1))
        // Backspace at the start of the line after a block leaves the line break
        val code = live.embeds[1]
        assertEquals(text to code.end + 1, live.keptWhole(text, text.removeRange(code.end, code.end + 1), code.end))
        // elsewhere, nothing to do
        assertEquals(null, live.keptWhole(text, text.dropLast(1), text.length - 1))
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
        assertEquals("one\n![new \\[words\\]](img/${"ab".repeat(32)}.webp) <!-- pallino: width=40% -->\ntwo", e.rewritten(text, "new [words]"))
        // Backspace at the start of the line under it leaves the text, and says which picture it was by
        val back = text.removeRange(e.end, e.end + 1)
        assertEquals(text to e.end + 1, live.keptWhole(text, back, e.end))
        assertEquals(e, live.pictureBy(e.end))
        // the cursor stays off its line; in code such a line is code
        assertEquals(text to e.end + 1, caretOffTaskLines(text, 8))
        assertEquals(null, caretOffTaskLines("```\n$picture\n```", 8))
    }

    @Test
    fun aFormulaWithNothingInItYetDoesNotOpenAnotherOne() {
        val text = "one\n\n$$\n\n$$\n\n| a | b |\n| - | - |\n| 1 | 2 |"
        // its "$$" stay as they are written, and what is under it is no formula
        val live = LiveMarkdown.of(text, room = { 1 })
        assertEquals(listOf(EmbedKind.Table), live.embeds.map { it.kind })
        assertTrue(inPlainBlock(text, 8))
        assertEquals(false, inPlainBlock(text, text.indexOf("| a")))
        // on its box from the first "$$" to the last, and so while it is written
        val box = listOf(LiveMarkdown.Kind.Fence, LiveMarkdown.Kind.Code, LiveMarkdown.Kind.Fence)
        assertEquals(box, live.lines.map { it.kind })
        assertEquals(box, LiveMarkdown.of("$$\nx\n$$\nwords", 1..1, room = { 1 }).lines.map { it.kind })
        assertEquals(emptyList<LiveMarkdown.Kind>(), LiveMarkdown.of("$$\nx\n$$\nwords", 3..3, room = { 1 }).lines.map { it.kind })
        // read, the same: what is between two formulas is words
        val read = parseBlocks("$$\n\n$$\nwords\n\n$$\nx\n\ny\n$$").map { it.kind to it.text }
        assertEquals(
            listOf(BlockKind.Paragraph to "$$", BlockKind.Paragraph to "$$", BlockKind.Paragraph to "words", BlockKind.Math to "x\n\ny"), read,
        )
        assertEquals(listOf("x"), LiveMarkdown.of(text.replaceRange(8, 8, "x"), room = { 1 }).embeds.filter { it.kind == EmbedKind.Math }.map { it.source })
    }

    @Test
    fun aCalloutHasItsTitleAndItsLines() {
        val live = LiveMarkdown.of("> [!TIP]\n> words\n\n> [!warning]- Mind\n> quote\n\n> plain")
        // each ">" is a wide space: the bar's room
        val shown = live.shown.lines().map { it.trim { c -> c.isWhitespace() } }
        assertEquals(listOf("Tip", "words", "", "Mind", "quote", "", "plain"), shown)
        assertEquals(listOf("TIP", "TIP", "WARNING", "WARNING", null), live.lines.map { it.callout })
        assertEquals(listOf(true, false, true, false, false), live.lines.map { it.calloutTitle })
        assertEquals("> [!TIP]", LiveMarkdown.of("> [!TIP]", revealed = 0..0).shown)
    }
}
