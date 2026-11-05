package com.gabriele.pallino.logic.notes

import com.gabriele.pallino.logic.noteProjectToken
import com.gabriele.pallino.logic.noteTags
import com.gabriele.pallino.logic.plainText
import com.gabriele.pallino.logic.portableMarkdown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownStylesTest {
    private fun texts(s: String) = inlineSegments(s).map { it.text }

    @Test
    fun strikeBoldItalicAndUnderscoreBold() {
        val segs = inlineSegments("~~old~~ ***both*** __strong__ _under_")
        assertEquals(listOf("old", " ", "both", " ", "strong", " ", "under"), segs.map { it.text })
        assertTrue(segs[0].strike)
        assertTrue(segs[2].bold && segs[2].italic)
        assertTrue(segs[4].bold && !segs[4].underline)
        assertTrue(segs[6].underline)
        // not inside words: snake__case and a~~b stay
        assertEquals(listOf("snake__case and a~~b and ~~ x ~~"), texts("snake__case and a~~b and ~~ x ~~"))
    }

    @Test
    fun stylesGoInsideOneAnother() {
        val segs = inlineSegments("**see [docs](https://x.org) and #tag**")
        assertEquals(listOf("see ", "docs", " and ", "#tag"), segs.map { it.text })
        assertTrue(segs.all { it.bold })
        assertEquals("https://x.org", segs[1].link)
        assertTrue(segs[3].tag)
        assertTrue(inlineSegments("~~*gone*~~").single().let { it.strike && it.italic })
    }

    @Test
    fun codeIsShownAsItIsWritten() {
        val segs = inlineSegments("Run `a **b** #c [d](e)` now")
        assertEquals(listOf("Run ", "a **b** #c [d](e)", " now"), segs.map { it.text })
        assertTrue(segs[1].code && !segs[1].bold && segs[1].link == null)
        assertEquals(listOf("Use ", "a`b", "!"), texts("Use `` a`b ``!"))
        assertEquals("Run make all", plainText("Run `make all`"))
    }

    @Test
    fun aBackslashMakesAMarkStandForItself() {
        assertEquals("*not italic* and #1", inlinePlainText("\\*not italic\\* and \\#1"))
        assertTrue(inlineSegments("\\*not italic\\*").none { it.italic })
        assertEquals("C:\\Users\\me", inlinePlainText("C:\\Users\\me"))
        assertEquals("[not](a link)", inlinePlainText("\\[not](a link)"))
    }

    @Test
    fun codeAndEscapedMarksAreNeitherTagsNorProjects() {
        val body = "Fix `#include` and `x = &y`, \\#notag \\&noproject **[a #b](https://x.org)** #real &mine"
        assertEquals(listOf("real"), noteTags(body))
        assertEquals("mine", noteProjectToken(body))
        assertNull(noteProjectToken("`&p`"))
        // the export keeps code as it is
        assertEquals("`==a== _b_` c", portableMarkdown("`==a== _b_` ==c=="))
    }
}
