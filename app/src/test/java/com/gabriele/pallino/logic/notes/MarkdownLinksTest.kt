package com.gabriele.pallino.logic.notes

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.gabriele.pallino.ui.notes.linkPasted
import com.gabriele.pallino.logic.noteProjectToken
import com.gabriele.pallino.logic.noteTags
import com.gabriele.pallino.logic.plainText
import com.gabriele.pallino.logic.portableMarkdown
import com.gabriele.pallino.logic.stripProjects
import com.gabriele.pallino.logic.stripTags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownLinksTest {
    private fun links(s: String) = inlineSegments(s).filter { it.link != null }.map { it.text to it.link }

    @Test
    fun aLinkShowsItsWordsAndOpensItsAddress() {
        val segs = inlineSegments("See [the docs](https://x.org/a_b) now")
        assertEquals(listOf("See ", "the docs", " now"), segs.map { it.text })
        assertEquals("https://x.org/a_b", segs[1].link)
        // the words keep their styles, the address its brackets
        assertEquals(listOf("bold" to "https://en.wikipedia.org/wiki/Foo_(bar)"), links("[**bold**](https://en.wikipedia.org/wiki/Foo_(bar))"))
        assertTrue(inlineSegments("[**bold**](https://x.org)").single().bold)
        // a title, and an address in angle brackets with spaces: the way bookmarks are written
        assertEquals(listOf("Page" to "https://x.org/a%20b"), links("""[Page](<https://x.org/a b> "bookmark")"""))
        assertEquals(listOf("A [guide]" to "https://x.org"), links("""[A \[guide\]](https://x.org 'title')"""))
        // a picture is a link with its words, for now
        assertEquals(listOf("Diagram" to "https://x.org/d.png", "image" to "https://x.org/e.png"), links("![Diagram](https://x.org/d.png) ![](https://x.org/e.png)"))
    }

    @Test
    fun addressesWrittenAsTheyAreAreLinks() {
        assertEquals(listOf("https://x.org/a" to "https://x.org/a"), links("Go to https://x.org/a."))
        assertEquals(listOf("https://x.org/a" to "https://x.org/a"), links("(see https://x.org/a)"))
        assertEquals("(see ", inlineSegments("(see https://x.org/a)").first().text)
        assertEquals(")", inlineSegments("(see https://x.org/a)").last().text)
        assertEquals(listOf("https://en.wikipedia.org/wiki/Foo_(bar)" to "https://en.wikipedia.org/wiki/Foo_(bar)"), links("https://en.wikipedia.org/wiki/Foo_(bar), ok"))
        assertEquals(listOf("www.x.org" to "https://www.x.org"), links("at www.x.org!"))
        assertEquals(listOf("https://x.org" to "https://x.org", "a@b.org" to "mailto:a@b.org"), links("<https://x.org> <a@b.org>"))
    }

    @Test
    fun whatIsNotALinkStaysText() {
        listOf("[x] y", "[x] (y)", "x.org", "user@www.x.org", "[ ] to do", "[a]()").forEach { assertEquals(it, emptyList<Any>(), links(it)) }
        // a link to something a phone can't open keeps its words and opens nothing
        val script = inlineSegments("[click](javascript:alert(1)) [file](notes.md)")
        assertEquals(listOf("click", " ", "file"), script.map { it.text })
        assertTrue(script.all { it.link == null })
        assertNull(webAddress("ftp://x.org"))
        assertEquals("tel:+39123", webAddress("tel:+39123"))
    }

    @Test
    fun addressesAndLinkWordsAreNeitherTagsNorProjects() {
        val body = "Read https://x.org/page?a=1&b=2#frag and [about #rust](https://y.org/#top) <https://z.org/?&ref=x> #real &mine"
        assertEquals(listOf("real"), noteTags(body))
        assertEquals("mine", noteProjectToken(body))
        assertNull(noteProjectToken("https://x.org/?&ref=x"))
        // taking the project and the tags out leaves the addresses as they were written
        assertEquals("Read https://x.org/?&ref=x now", stripProjects("Read https://x.org/?&ref=x &mine now"))
        assertEquals("See [a #b](https://x.org/#c)", stripTags("See [a #b](https://x.org/#c) #real"))
        assertEquals("Docs and https://y.org", plainText("[Docs](https://x.org) and https://y.org"))
    }

    @Test
    fun takingAProjectOutTidiesOnlyItsLine() {
        assertEquals("Plan\n```\nx   = 1\n```\n- buy milk", stripProjects("Plan &home\n```\nx   = 1\n```\n- buy milk &home"))
        assertEquals("a   b\nc d", stripProjects("a   b\nc &p  d"))
    }

    @Test
    fun exportLeavesAddressesAsTheyAre() {
        assertEquals("https://x.org/_a_/b hi [w](https://y.org/_c_)", portableMarkdown("https://x.org/_a_/b ==hi== [w](https://y.org/_c_)"))
        assertEquals("plain underline", portableMarkdown("plain _underline_"))
    }

    @Test
    fun anAddressPastedOverSelectedWordsLinksThem() {
        val old = TextFieldValue("Read the docs today", TextRange(5, 13))
        val pasted = TextFieldValue("Read https://x.org/a today", TextRange(18))
        val linked = linkPasted(old, pasted)
        assertEquals("Read [the docs](https://x.org/a) today", linked.text)
        assertEquals(TextRange(32), linked.selection)
        // other words pasted, or nothing selected, stay as they are
        val words = TextFieldValue("Read more today", TextRange(9))
        assertEquals(words, linkPasted(old, words))
        val noSelection = TextFieldValue("Read the docs today", TextRange(5))
        val typed = TextFieldValue("Read https://x.org/athe docs today", TextRange(18))
        assertEquals(typed, linkPasted(noSelection, typed))
    }
}
