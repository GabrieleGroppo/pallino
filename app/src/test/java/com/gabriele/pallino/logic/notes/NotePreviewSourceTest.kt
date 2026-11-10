package com.gabriele.pallino.logic.notes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A card made from the start of a note shows what one made from the whole text would. */
class NotePreviewSourceTest {
    /** Pieces of notes as the parser's tests write them; each ends its line. */
    private val pieces = listOf(
        "# A title\n", "## Section\n", "Plain words of a paragraph, long enough to wrap on a card.\n",
        "- [ ] a to-do with **bold** #tag\n", "- [x] done\n  - [ ] under it\n", "- item\n    - deeper\n- back\n",
        "1. first\n2) second\n", "> a quote\nthat goes on lazily\n> and on\n", "> [!TIP]- Folded\n> inside\n",
        "| a | b |\n|---|--:|\n| 1 | \$x|y\$ |\n| `c|d` | e |\n", "```kotlin\nval x = 1\n// #no\n```\n",
        "````\n```\nnested\n````\n", "~~~\ncode\n~~~\n", "\$\$\n\\frac{a}{b}\n\$\$\n", "\$\$ x^2 \$\$\n",
        "Sia \$x \\in \\mathbb{R}\$ allora.\n", "<!-- a comment -->words after\n", "<!-- one that\ngoes over lines\n-->\n",
        "#only #tags\n", "---\n", "See [the guide][docs] and [Docs].\n", "\n", "\n",
        "A long line " + "of words ".repeat(60) + "\n",
        "```\n" + (1..40).joinToString("") { "line $it of code\n" } + "```\n",
    )

    /** A note of about [length] made of [pieces], from [seed], with the link it uses defined at its end. */
    private fun note(seed: Int, length: Int = 6000): String = buildString {
        var x = seed.toLong() * 7919 + 17
        while (this.length < length) {
            x = (x * 1103515245 + 12345) and 0x7fffffff
            append(pieces[(x % pieces.size).toInt()])
        }
        append("\n[docs]: https://x.org/guide\n")
    }

    private fun assertSameCard(body: String, titleLine: Int? = null) {
        val source = previewSource(body)
        val whole = cardBlocks(body, titleLine)
        val start = cardBlocks(source, titleLine)
        assertEquals(body.take(200), whole, start)
        val refs = noteReferences(body)
        val own = noteReferences(source)
        start.forEach { assertEquals(inlineSegments(it.text, refs), inlineSegments(it.text, own)) }
    }

    @Test
    fun theCardIsTheSameFromTheStartOfAnyNote() {
        (0 until 300).forEach { seed ->
            val body = note(seed)
            assertSameCard(body)
            // the heading the title is taken from isn't shown: one more block comes in
            parseBlocks(body).firstOrNull { it.kind == BlockKind.H1 }?.let { assertSameCard(body, it.line) }
        }
    }

    @Test
    fun aHeavyNoteGivesAShortStart() {
        listOf(heavyMath(150), heavyProse(150)).forEach { body ->
            val source = previewSource(body)
            assertTrue(source.length.toString(), source.length < 4000)
            assertTrue(body.startsWith(source))
            assertSameCard(body)
        }
    }

    @Test
    fun aShortNoteIsItsWholeText() {
        val body = "# Title\n- [ ] milk"
        assertEquals(body, previewSource(body))
    }

    @Test
    fun aCodeBlockCutThroughIsTakenWhole() {
        val body = "Intro\n```\n" + (1..300).joinToString("") { "code line $it\n" } + "```\nafter\n" + "more words\n".repeat(400)
        val source = previewSource(body)
        assertTrue(source.contains("code line 300\n```"))
        assertSameCard(body)
    }

    @Test
    fun aVeryLongCodeBlockIsClosedWhereItIsCut() {
        val body = "Intro\n````\n" + (1..3000).joinToString("") { "code line $it\n" } + "````\nafter\n"
        val source = previewSource(body)
        assertTrue(source.length < 20_000)
        assertTrue(source.endsWith("\n````"))
        val code = cardBlocks(source, null).single { it.kind == BlockKind.Code }
        assertTrue(code.text.startsWith("code line 1\ncode line 2\ncode line 3\ncode line 4"))
    }

    @Test
    fun aFormulaCutThroughIsTakenWhole() {
        val body = "Intro\n" + "words\n".repeat(150) + "\$\$\n" + (1..200).joinToString("") { "a_$it + " } + "\n\\\\\nb\n\$\$\n" + "after\n".repeat(400)
        assertSameCard(body)
    }

    @Test
    fun aCommentCutThroughStaysHidden() {
        val body = "Intro\n<!-- hidden\n" + "still hidden\n".repeat(400) + "-->\nshown\n" + "more\n".repeat(400)
        val source = previewSource(body)
        assertTrue(cardBlocks(source, null).none { "hidden" in it.text })
        assertSameCard(body)
    }

    @Test
    fun aLinkDefinedAtTheEndStillOpens() {
        val body = "Read [the guide][docs].\n" + "words of the note\n".repeat(400) + "[docs]: https://x.org/guide\n"
        val source = previewSource(body)
        assertTrue(source.length < body.length)
        assertEquals("https://x.org/guide", noteReferences(source).link("docs"))
        assertSameCard(body)
    }
}
