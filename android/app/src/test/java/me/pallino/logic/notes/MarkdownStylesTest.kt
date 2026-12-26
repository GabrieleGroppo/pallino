package me.pallino.logic.notes

import me.pallino.logic.noteProjectToken
import me.pallino.logic.noteTags
import me.pallino.logic.plainText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownStylesTest {
    private fun texts(s: String) = inlineSegments(s).map { it.text }

    @Test
    fun boldItalicAndTheirUnderscores() {
        val segs = inlineSegments("*old* ***both*** __strong__ _under_")
        assertEquals(listOf("old", " ", "both", " ", "strong", " ", "under"), segs.map { it.text })
        assertTrue(segs[0].italic)
        assertTrue(segs[2].bold && segs[2].italic)
        assertTrue(segs[4].bold && !segs[4].italic)
        assertTrue(segs[6].italic && !segs[6].bold)
        // not inside words: snake__case stays
        assertEquals(listOf("snake__case and __ x __"), texts("snake__case and __ x __"))
    }

    @Test
    fun stylesGoInsideOneAnother() {
        val segs = inlineSegments("**see [docs](https://x.org) and #tag**")
        assertEquals(listOf("see ", "docs", " and ", "#tag"), segs.map { it.text })
        assertTrue(segs.all { it.bold })
        assertEquals("https://x.org", segs[1].link)
        assertTrue(segs[3].tag)
        assertTrue(inlineSegments("__*gone*__").single().let { it.bold && it.italic })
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
    }
}
