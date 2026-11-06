package com.gabriele.pallino.logic.notes

import com.gabriele.pallino.logic.NoteStats
import com.gabriele.pallino.logic.noteProjectToken
import com.gabriele.pallino.logic.noteTags
import com.gabriele.pallino.logic.noteTitleFrom
import com.gabriele.pallino.logic.parseNoteMarkdown
import com.gabriele.pallino.logic.portableMarkdown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The parser taken as a whole, on what notes and imported files really hold, more than on one rule at a time as the
 * other Markdown tests do.
 */
class MarkdownGeneralTest {
    private fun kinds(s: String) = parseBlocks(s).map { it.kind }

    /** A line as it shows: "b" for each bold piece, "i" for italic and so on, the plain ones as they are. */
    private fun look(s: String) = inlineSegments(s).joinToString("|") { seg ->
        val marks = listOfNotNull(
            "b".takeIf { seg.bold }, "i".takeIf { seg.italic }, "u".takeIf { seg.underline }, "h".takeIf { seg.highlight },
            "s".takeIf { seg.strike }, "c".takeIf { seg.code }, "t".takeIf { seg.tag }, seg.link?.let { "→$it" },
        )
        (if (marks.isEmpty()) "" else marks.joinToString("") + ":") + seg.text
    }

    @Test
    fun aNoteWithALittleOfEverything() {
        val note = """
            # Trip
            Some *words* with a #tag and [a link](https://x.org).

            - [ ] pack
              - [x] socks
            1. first
            2) second

            > a quote
            > on two lines

            > [!TIP] Bring water
            > It's hot

            ---
            ```kotlin
            val a = 1 // #notag
            ```
            | Item | Cost |
            |------|-----:|
            | Room | 120 |

            Text[^1]

            [^1]: The note
        """.trimIndent()
        val blocks = parseBlocks(note)
        assertEquals(
            listOf(
                BlockKind.H1, BlockKind.Paragraph, BlockKind.Todo, BlockKind.Todo, BlockKind.Numbered, BlockKind.Numbered,
                BlockKind.Quote, BlockKind.Quote, BlockKind.Rule, BlockKind.Code, BlockKind.Table, BlockKind.Paragraph,
                BlockKind.Footnote,
            ),
            blocks.map { it.kind },
        )
        assertEquals(listOf("tag"), noteTags(note))
        assertEquals(1, blocks[3].level)
        assertEquals("TIP", blocks[7].callout?.kind)
    }

    @Test
    fun aHeadingNeedsASpaceAfterItsMarks() {
        assertEquals(listOf(BlockKind.Paragraph), kinds("#tag not a heading"))
        assertEquals(listOf(BlockKind.Paragraph), kinds("####### seven"))
        assertEquals(listOf(BlockKind.H1), kinds("#\tTab"))
        assertEquals("**bold** `code` #tag", parseBlocks("# **bold** `code` #tag").single().text)
    }

    @Test
    fun listsStartInEveryWayAndKeepTheirNumbers() {
        assertEquals(List(3) { BlockKind.Bullet }, kinds("* a\n+ b\n- c"))
        assertEquals(listOf("5.", "7.", "1)"), parseBlocks("5. a\n7. b\n1) c").map { it.marker })
        assertEquals(listOf(BlockKind.Paragraph, BlockKind.Paragraph), kinds("-a\n1."))
        assertEquals(listOf(0, 1, 2, 3, 3), parseBlocks("- a\n    - b\n        - c\n            - d\n                - e").map { it.level })
        assertEquals(listOf(0, 1, 2), parseBlocks("- a\n\t- b\n\t\t- c").map { it.level })
        assertEquals(listOf(true, true, false), parseBlocks("- [x] a\n* [X] b\n+ [ ] c").map { it.done })
    }

    @Test
    fun anUnclosedMarkStaysAsItIsWritten() {
        listOf("**bold", "*it", "`code", "~~gone", "==mark", "[words](").forEach { assertEquals(it, look(it)) }
        assertEquals(listOf(BlockKind.Paragraph, BlockKind.Paragraph), kinds("```\nnot closed"))
    }

    @Test
    fun marksInsideWordsAndNumbersStayAsTheyAre() {
        listOf("2*3*4", "2 * 3 * 4", "a*b*c", "snake_case_word", "* not italic *", "~~ not gone ~~", "C# a#b #").forEach {
            assertEquals(it, look(it))
        }
    }

    @Test
    fun stylesGoInsideOneAnother() {
        assertEquals("sb:x", look("~~**x**~~").replace("bs:", "sb:"))
        assertEquals("bh:x", look("**==x==**"))
        assertEquals("iu:x", look("_*x*_"))
        assertEquals("bc:code|b: in bold", look("**`code` in bold**"))
        assertEquals("c:**not bold**", look("`**not bold**`"))
    }

    @Test
    fun linksAreOnlyWhatOpensSafely() {
        assertEquals("→https://x.org:a", look("""[a](https://x.org "title")"""))
        assertEquals("→https://en.wikipedia.org/wiki/Foo_(bar):a", look("[a](https://en.wikipedia.org/wiki/Foo_(bar))"))
        assertEquals("→https://x.org/a%20b:a", look("[a](<https://x.org/a b>)"))
        assertEquals("(|→https://x.org:https://x.org|)", look("(https://x.org)"))
        assertEquals("→https://x.org:https://x.org|.", look("https://x.org."))
        // words, not links: no way to open them, and nothing that could run
        assertEquals("a", look("[a](javascript:alert(1))"))
        assertEquals("a", look("[a](x.org)"))
    }

    @Test
    fun onlyProseHasTagsAndProjects() {
        assertEquals(listOf("a", "g"), noteTags("#a `#b` https://x.org/#c [#d](https://x.org) \\#e\n```\n#f\n```\n#g"))
        assertEquals("alpha", noteProjectToken("&alpha a"))
        assertEquals(null, noteProjectToken("`&x`"))
        assertEquals(null, noteProjectToken("https://x.org/?a=1&ref=x"))
    }

    @Test
    fun aTableIsOneOnlyWithAsManyColumnsAsItsHeader() {
        assertEquals(listOf(BlockKind.Paragraph, BlockKind.Paragraph, BlockKind.Paragraph), kinds("| a | b |\n|---|\n| 1 |"))
        assertEquals(listOf(BlockKind.Table), kinds("a | b\n---|---\n1 | 2"))
        assertEquals(listOf("1", ""), parseBlocks("| a | b |\n|---|---|\n| 1 |").single().table!!.rows.single())
        assertEquals(listOf("1", "2"), parseBlocks("| a | b |\n|---|---|\n| 1 | 2 | 3 |").single().table!!.rows.single())
        assertEquals(listOf("`c|d`", "e"), parseBlocks("| a | b |\n|---|---|\n| `c|d` | e |").single().table!!.rows.single())
        assertEquals(listOf(BlockKind.Paragraph, BlockKind.Table, BlockKind.Paragraph), kinds("text\n|a|b|\n|-|-|\n|1|2|\nafter"))
    }

    @Test
    fun otherAlphabetsAndEmojiAreWordsLikeAnyOther() {
        assertEquals(listOf(BlockKind.H1, BlockKind.Bullet), kinds("# 标题\n- 项目"))
        assertEquals("مرحبا |b:بالعالم", look("مرحبا **بالعالم**"))
        assertEquals("😀 |b:emoji| 😀", look("😀 **emoji** 😀"))
        assertEquals("t:#età", look("#età"))
    }

    @Test
    fun nothingWrittenIsNoBlocks() {
        listOf("", "\n\n\n", "   ", "\t").forEach { assertEquals(emptyList<BlockKind>(), kinds(it)) }
    }

    @Test
    fun aLinksWordsHoldBracketsInPairs() {
        assertEquals("→https://x.org:a [b] c", look("[a [b] c](https://x.org)"))
        assertEquals("→https://x.org:[a]", look("[[a]](https://x.org)"))
        assertEquals("→https://x.org:a]b", look("""[a\]b](https://x.org)"""))
        assertEquals("→https://x.org:a[b", look("""[a\[b](https://x.org)"""))
        // an open "[" isn't part of the link after it
        assertEquals("[a |→https://x.org:b", look("[a [b](https://x.org)"))
    }

    @Test
    fun aReferenceTakesTheSameWordsAsALink() {
        val refs = noteReferences("[id]: https://x.org")
        val seg = inlineSegments("[a [b] c][id]", refs).single()
        assertEquals("a [b] c" to "https://x.org", seg.text to seg.link)
    }

    @Test
    fun oftenPastedTextIsReadInReasonableTime() {
        val json = "[" + (1..2000).joinToString(",") { """{"id":$it,"n":"x"}""" } + "]"
        val lines = (1..5000).joinToString("\n") { "line $it **bold** #tag" }
        val brackets = "[".repeat(50_000)
        val comments = "<!-- a --> ".repeat(5000)
        val footnote = "[^1]: a\n" + "  words\n".repeat(20_000)
        listOf(json, lines, brackets, "[a".repeat(25_000), "[a]".repeat(16_000), comments, "`<!-- a -->` ".repeat(5000), footnote).forEach { text ->
            val start = System.nanoTime()
            parseBlocks(text).forEach { inlineSegments(it.text) }
            proseOnly(text)
            assertTrue((System.nanoTime() - start) / 1_000_000 < 2_000)
        }
    }

    @Test
    fun boldAroundItalicAndItalicAroundBold() {
        assertEquals("b:bold |bi:nested|b: more", look("**bold *nested* more**"))
        assertEquals("i:it |bi:nested|i: more", look("*it **nested** more*"))
    }

    @Test
    fun aStyleInsideAnotherCanBeAtEitherEnd() {
        assertEquals("b:bold |bi:nested", look("**bold *nested***"))
        assertEquals("bi:nested|b: bold", look("***nested* bold**"))
        assertEquals("i:it |bi:nested", look("*it **nested***"))
        assertEquals("bi:nested|i: it", look("***nested** it*"))
        assertEquals("bi:both", look("***both***"))
    }

    @Test
    fun oneStarInBoldIsAStar() {
        assertEquals("b:2*3*4", look("**2*3*4**"))
        assertEquals("b:a * b", look("**a * b**"))
        assertEquals("b:a| and |b:b", look("**a** and **b**"))
        assertEquals("i:a| and |i:b", look("*a* and *b*"))
        assertEquals("bc:*|b: code", look("**`*` code**"))
    }

    @Test
    fun marksLeftOpenByANestedStyleStayAsTheyAreWritten() {
        listOf("**", "***", "****", "*** ***", "**a*", "*a**", "***a", "a***", "* a *").forEach { assertEquals(it, look(it)) }
        assertEquals("*|b:a", look("***a**"))
    }

    @Test
    fun marksWithSpacesAroundThemArentStyles() {
        listOf("a == 1 and b == 2", "x==1 and y==2", "a==b==c", "2 ** 3 ** 4", "** not bold **", "== not marked ==").forEach {
            assertEquals(it, look(it))
        }
        assertEquals("(|h:marked|)", look("(==marked==)"))
    }

    @Test
    fun exportingLeavesWhatIsntAHighlightAsItIsWritten() {
        assertEquals("a == 1 and b == 2", portableMarkdown("a == 1 and b == 2"))
        assertEquals("x==1\ny==2", portableMarkdown("x==1\ny==2"))
        assertEquals("marked", portableMarkdown("==marked=="))
    }

    @Test
    fun aHeadingsClosingMarksArentItsWords() {
        assertEquals("Title", parseBlocks("## Title ##").single().text)
        assertEquals("Title", parseBlocks("# Title ####  ").single().text)
        assertEquals("", parseBlocks("## ##").single().text)
        // these are its words: no space before them, a #tag, an escaped "#"
        listOf("C#", "See #tag", "A \\#").forEach { assertEquals(it, parseBlocks("# $it").single().text) }
        assertEquals("Title", noteTitleFrom("# Title #"))
        assertEquals("Title", parseNoteMarkdown("# Title #\nWords").title)
    }

    @Test
    fun aHeadingCanStartUpToThreeSpacesIn() {
        assertEquals(listOf(BlockKind.H1), kinds("  # Title"))
        assertEquals("Title", parseBlocks("   ## Title").single().text)
        assertEquals(listOf(BlockKind.Paragraph), kinds("    # Four spaces"))
        assertEquals(true, NoteStats("  # Title").hasHeading)
        assertEquals(emptyList<String>(), noteTags("  # Title"))
    }

    @Test
    fun aFootnoteGoesOnOnTheIndentedLinesUnderIt() {
        assertEquals("first second third", parseBlocks("[^1]: first\n    second\n\tthird").single().text)
        assertEquals("words", parseBlocks("[^1]:\n  words").single().text)
        assertEquals(listOf(BlockKind.Footnote, BlockKind.Paragraph), kinds("[^1]: first\nnot indented"))
        assertEquals(listOf(BlockKind.Footnote, BlockKind.Paragraph), kinds("[^1]: first\n\n    after a blank line"))
    }

    @Test
    fun whatHasAMeaningOfItsOwnDoesntGoOnAFootnote() {
        assertEquals(listOf(BlockKind.Footnote, BlockKind.Todo), kinds("[^1]: first\n  - [ ] still a to-do"))
        assertEquals(listOf(BlockKind.Footnote, BlockKind.Footnote), kinds("[^1]: first\n  [^2]: second"))
        assertEquals(listOf(BlockKind.Footnote, BlockKind.Code), kinds("[^1]: first\n  ```\n  x\n  ```"))
        assertEquals(listOf(BlockKind.Footnote, BlockKind.Table), kinds("[^1]: first\n  | a | b |\n  |---|---|\n  | 1 | 2 |"))
    }

    @Test
    fun aFootnoteWrittenTwiceKeepsTheFirst() {
        fun notes(s: String) = parseBlocks(s).filter { it.kind == BlockKind.Footnote }.map { it.text to it.level }
        assertEquals(listOf("one" to 1), notes("a[^1]\n[^1]: one\n[^1]: two"))
        assertEquals(listOf("one" to 1), notes("a[^A]\n[^A]: one\n[^a]: two"))
    }

    @Test
    fun aCommentInCodeIsCode() {
        listOf("`<!-- x -->`", "see `<!-- x -->` here", "\$a <!-- b --> c\$", "\\<!-- x -->").forEach {
            assertEquals(it, parseBlocks(it).single().text)
        }
        assertEquals("see `<!--` and ", parseBlocks("see `<!--` and <!-- hidden -->").single().text)
    }

    @Test
    fun aCommentOpenedBeforeCodeEndsWhereItEnds() {
        assertEquals("a b", parseBlocks("a <!-- `x --> b").single().text)
    }

    @Test
    fun aCommentLeavesNoGap() {
        assertEquals("a b", parseBlocks("a <!-- hidden --> b").single().text)
        assertEquals("ab", parseBlocks("a<!-- hidden -->b").single().text)
        assertEquals("a b", parseBlocks("a <!-- hidden -->b").single().text)
    }

    @Test
    fun aCommentOnManyLinesKeepsTheLinesUnderItInTheirPlace() {
        val blocks = parseBlocks("<!-- a\nb\nc --> d\n- [ ] e")
        assertEquals(listOf(2 to " d", 3 to "e"), blocks.map { it.line to it.text })
    }

    @Test
    fun threeUnderscoresAreBoldAndUnderlined() {
        assertEquals("bu:both", look("___both___"))
        assertEquals("a |bu:both| b", look("a ___both___ b"))
        listOf("snake___case", "___open", "___", "___ not ___").forEach { assertEquals(it, look(it)) }
        assertEquals(listOf(BlockKind.Rule), kinds("___"))
        assertEquals("__both__ and x", portableMarkdown("___both___ and _x_"))
    }
}
