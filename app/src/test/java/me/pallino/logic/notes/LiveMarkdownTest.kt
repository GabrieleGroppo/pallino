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
    private val k = LiveMarkdown.KEPT
    private val sea = "img/" + "0a".repeat(32) + ".webp"

    @Test
    fun blocksAndFormulasAreDrawnWholeOnTheRoomKept() {
        val text = "Area \$x^2\$ here.\n| a | b |\n| - | - |\n| 1 | 2 |\n$$\n\\int f\n$$\n![Sea]($sea)\nEnd"
        val live = LiveMarkdown.of(text, room = all)
        assertEquals("Area $k here.\n$k\n$k\n$k\n$k\n$k\n$k\nEnd", live.shown)
        assertEquals(listOf(EmbedKind.Formula, EmbedKind.Table, EmbedKind.Math, EmbedKind.Picture), live.embeds.map { it.kind })
        assertEquals(listOf("x^2", "| a | b |\n| - | - |\n| 1 | 2 |", "\\int f", "![Sea]($sea)"), live.embeds.map { it.source })
        assertEquals(sea, live.embeds.last().info)
        assertTrue(live.embeds.all { it.drawn })
        // no place inside: before it or after it
        val formula = live.embeds[2]
        assertEquals(formula.end, live.toWritten(live.shownRange(formula).first + 1))
        assertEquals(formula.start, live.toWritten(live.shownRange(formula).first))
    }

    @Test
    fun codeIsLinesOfTextWithItsFencesOutOfSightAwayFromTheCursor() {
        val text = "```kotlin\nval a = **b**\n```\nend"
        val away = LiveMarkdown.of(text, revealed = 3..3, room = all)
        // the same text either way: nothing moves as the cursor comes and goes
        assertEquals(text, away.shown)
        assertEquals(listOf(Kind.Fence, Kind.Code, Kind.Fence), away.lines.map { it.kind })
        assertEquals(listOf("```kotlin", "```"), looks(away, Look.Hidden))
        assertEquals(EmbedKind.Code to "val a = **b**", away.embeds.single().let { it.kind to it.source })
        assertTrue(away.embeds.none { it.drawn })
        // in its words the fences stay out of sight, on a fence that one is there to be written
        assertEquals(listOf("```kotlin", "```"), looks(LiveMarkdown.of(text, revealed = 1..1, room = all), Look.Hidden))
        val on = LiveMarkdown.of(text, revealed = 0..0, room = all)
        assertEquals(listOf("```"), looks(on, Look.Hidden))
        assertEquals(listOf("```kotlin"), looks(on, Look.Mark))
        // not closed yet: as it is written
        val open = LiveMarkdown.of("```\nopen", room = all)
        assertEquals(emptyList<String>(), looks(open, Look.Hidden))
        assertEquals("```\nopen", open.shown)
    }

    @Test
    fun whatTheCursorIsOnOrHasNoRoomStaysAsWritten() {
        val text = "a \$x\$ b\n```mermaid\ngraph TD\n```\n$$\ny\n$$"
        val live = LiveMarkdown.of(text, revealed = 0..0, room = all)
        assertEquals(listOf(EmbedKind.Formula, EmbedKind.Diagram, EmbedKind.Math), live.embeds.map { it.kind })
        assertEquals(listOf(false, true, true), live.embeds.map { it.drawn })
        assertTrue(live.shown.startsWith("a \$x\$ b\n"))
        assertEquals(listOf("$", "$"), looks(live, Look.Mark))
        // the cursor in a diagram or a formula: its source only, on the box code has
        val diagram = LiveMarkdown.of(text, revealed = 2..2, room = all)
        assertEquals(listOf(true, false, true), diagram.embeds.map { it.drawn })
        assertEquals(listOf(Kind.Fence, Kind.Code, Kind.Fence), diagram.lines.map { it.kind })
        val formula = LiveMarkdown.of(text, revealed = 5..5, room = all)
        assertEquals(listOf(true, true, false), formula.embeds.map { it.drawn })
        assertEquals(listOf(4, 5, 6), formula.lines.filter { it.kind == Kind.Code || it.kind == Kind.Fence }.map { it.index })
        // no room: as written
        assertTrue(LiveMarkdown.of(text, room = { 0 }).embeds.none { it.drawn })
    }

    @Test
    fun aFormulaWithNothingInItYetIsABoxToWriteIn() {
        val live = LiveMarkdown.of("$$\n\n$$\nend", revealed = 3..3, room = all)
        assertEquals("$$\n\n$$\nend", live.shown)
        assertEquals(listOf(Kind.Fence, Kind.Code, Kind.Fence), live.lines.map { it.kind })
    }

    @Test
    fun aTableStaysDrawnWithTheCursorInItButOneWrittenByHand() {
        val text = "| a | b |\n| - | - |\n| 1 | 2 |\nend"
        assertTrue(LiveMarkdown.of(text, revealed = 2..2, room = all).embeds.single().drawn)
        val byHand = LiveMarkdown.of(text, revealed = 2..2, room = all, tableWritten = true)
        assertTrue(!byHand.embeds.single().drawn)
        assertEquals(text, byHand.shown)
        // left, it is drawn
        assertTrue(LiveMarkdown.of(text, revealed = 3..3, room = all, tableWritten = true).embeds.single().drawn)
    }

    @Test
    fun aPictureStaysDrawnWithTheCursorOnIt() {
        val text = "a\n![Sea]($sea) <!-- pallino: width=50% -->\nb"
        val live = LiveMarkdown.of(text, revealed = 1..1, room = all)
        assertTrue(live.embeds.single().drawn)
        assertEquals("a\n$k\n$k\nb", live.shown)
        // one among words stays as it is written
        assertEquals("a ![x]($sea) b", shown("a ![x]($sea) b"))
    }

    @Test
    fun aCalloutIsABoxWithItsIconInThePlaceOfItsMarks() {
        val text = "> [!TIP] Buy **milk**\n> - one\n> two\nend"
        val live = LiveMarkdown.of(text, revealed = 3..3)
        assertEquals("$k$k${k}Buy milk\n• one\ntwo\nend", live.shown)
        val box = live.callouts.single()
        assertEquals("TIP" to "Buy **milk**", box.box.kind to box.box.title)
        assertEquals("> [!TIP] Buy **milk**\n> - one\n> two", text.substring(box.start, box.end))
        assertTrue(!box.written && !box.folded)
        assertTrue(live.lines.none { it.kind == Kind.Quote })
        // the cursor in it: its marks, faint, on all its lines
        val written = LiveMarkdown.of(text, revealed = 1..1)
        assertEquals("> [!TIP] Buy **milk**\n> - one\n> two\nend".replace("**milk**", "milk").replace("- one", "• one"), written.shown)
        assertTrue(written.callouts.single().written)
        assertEquals(listOf("> [!TIP] ", "> ", "> "), looks(written, Look.Mark))
    }

    @Test
    fun aCalloutWithoutATitleSaysItsKind() {
        val live = LiveMarkdown.of("> [!WARNING]\n> Hot\n\nend", revealed = 3..3)
        assertEquals("$k$k${k}Warning\nHot\n\nend", live.shown)
        // the cursor in the head stays by its marks: nothing is written in the name
        assertEquals("> [!WARNING]\n> Hot\n\nend", shown("> [!WARNING]\n> Hot\n\nend", 0..0))
    }

    @Test
    fun aClosedCalloutShowsItsTitleOnly() {
        val text = "> [!NOTE]- More\n> hidden\n> lines\nend"
        val live = LiveMarkdown.of(text, revealed = 3..3)
        assertEquals("$k$k${k}More\nend", live.shown)
        assertTrue(live.callouts.single().folded)
        // opened by a tap, or with the cursor in what it keeps out of sight
        assertEquals("$k$k${k}More\nhidden\nlines\nend", LiveMarkdown.of(text, revealed = 3..3, folded = { _, _ -> false }).shown)
        assertEquals("> [!NOTE]- More\n> hidden\n> lines\nend", shown(text, 1..1))
        assertEquals("> [!NOTE]- More\nend", shown(text, 0..0))
        // one that doesn't fold never closes
        assertEquals("$k$k${k}T\nx\nend", LiveMarkdown.of("> [!TIP] T\n> x\nend", revealed = 2..2, folded = { _, _ -> true }).shown)
    }

    @Test
    fun anItemUnderAnotherHasAHollowBullet() {
        val e = "\u2002"
        assertEquals("• a\n$e$e◦ b\n$e$e$e$e• c\n$e$e◦ d\n• e", shown("- a\n  - b\n    - c\n  - d\n- e"))
        assertEquals("• a\nwords\n$e$e• b", shown("- a\nwords\n  - b"))
    }

    @Test
    fun aKeyTakingAwayACharacterGoesIntoWhatIsDrawnWhole() {
        val text = "a\n$$\nx^2\n$$\nnext"
        val live = LiveMarkdown.of(text, room = all)
        val f = live.embeds.single()
        // Backspace at the start of the line under a formula: into its text, at its end
        val inside = text.indexOf("x^2") + 3
        assertEquals(FormattedText(text, inside), live.keptWhole(text, text.removeRange(f.end, f.end + 1), f.end))
        // Delete at the end of the line over it: into it, at its start
        assertEquals(FormattedText(text, f.start), live.keptWhole(text, text.removeRange(f.start - 1, f.start), f.start - 1))
        // elsewhere, nothing to do
        assertEquals(null, live.keptWhole(text, text.dropLast(1), text.length - 1))
    }

    @Test
    fun aKeyBesideATableGoesIntoItsLastOrFirstCell() {
        val text = "a\n| City | Days |\n| --- | --- |\n| Rome | 3 |\nnext"
        val live = LiveMarkdown.of(text, room = all)
        val t = live.embeds.single()
        assertEquals(FormattedText(text, text.indexOf("3 |") + 1), live.keptWhole(text, text.removeRange(t.end, t.end + 1), t.end))
        assertEquals(FormattedText(text, text.indexOf("City")), live.keptWhole(text, text.removeRange(t.start - 1, t.start), t.start - 1))
    }

    @Test
    fun aKeyBesideAPictureSelectsItFirst() {
        val text = "a\n![]($sea)\nnext"
        val live = LiveMarkdown.of(text, room = all)
        val p = live.embeds.single()
        val whole = FormattedText(text, p.start, p.end)
        assertEquals(whole, live.keptWhole(text, text.removeRange(p.end, p.end + 1), p.end))
        assertEquals(whole, live.keptWhole(text, text.removeRange(p.start - 1, p.start), p.start - 1))
    }

    @Test
    fun aSelectedPictureGoesWithItsLineAndWordsNeverTakeItsPlace() {
        val text = "a\n![]($sea)\nnext"
        val live = LiveMarkdown.of(text, room = all)
        val p = live.embeds.single()
        assertEquals(p, live.pictureSelected(p.start, p.end))
        assertEquals(null, live.pictureSelected(p.start, p.end - 1))
        fun typed(words: String, of: String = text) = LiveMarkdown.of(of, room = all).let { l ->
            val e = l.embeds.single()
            l.overPicture(e, of.replaceRange(e.start, e.end, words))
        }
        assertEquals(FormattedText("a\nnext", 2), typed(""))
        assertEquals(FormattedText("a\n![]($sea)\n\nnext", p.end + 1), typed("\n"))
        assertEquals(FormattedText("a\n![]($sea)\nx\nnext", p.end + 2), typed("x"))
        // an empty line under it is the one to write on
        val spaced = "![]($sea)\n\nnext"
        assertEquals(FormattedText(spaced, spaced.indexOf("\nnext")), typed("\n", spaced))
        assertEquals(FormattedText("", 0), typed("", "![]($sea)"))
    }

    @Test
    fun placesMapInOrderWhateverTheCursorIsOn() {
        val pieces = listOf(
            "# T", "a **b** `c` \$x\$", "- one", "  - [ ] two", "> quote", "> [!TIP]- T", "> - in", "> last", "```kt", "x", "```", "$$", "y", "$$",
            "| a | b |", "| - | - |", "| 1 | 2 |", "![p]($sea)", "", "[[ts:a1|Call]]", "<!-- pallino: done-last -->", "---",
        )
        repeat(300) { seed ->
            val random = SeededRandom(seed + 1L)
            val ls = List(1 + random(12)) { pieces[random(pieces.size)] }
            val text = ls.joinToString("\n")
            val line = random(ls.size + 1) - 1
            val live = LiveMarkdown.of(text, revealed = if (line < 0) null else line..line, room = all, tableWritten = random(2) == 0)
            var before = 0
            for (o in 0..text.length) {
                val s = live.toShown(o)
                assertTrue("$seed: $o of ${text.replace("\n", "⏎")}", s in before..live.shown.length)
                before = s
            }
            before = 0
            for (t in 0..live.shown.length) {
                val o = live.toWritten(t)
                assertTrue("$seed: $t of ${live.shown}", o in before..text.length)
                before = o
            }
        }
    }

    @Test
    fun lineOfCountsLineEnds() {
        assertEquals(0, LiveMarkdown.lineOf("ab\ncd", 2))
        assertEquals(1, LiveMarkdown.lineOf("ab\ncd", 3))
        assertEquals(1, LiveMarkdown.lineOf("ab\ncd", 99))
    }

    /** All that is read of a text, to compare two readings of it. */
    private fun all(l: LiveMarkdown) = listOf(l.shown, l.spans, l.lines, l.embeds, l.callouts, (0..l.text.length).map { l.toShown(it) }, (0..l.shown.length).map { l.toWritten(it) })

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
