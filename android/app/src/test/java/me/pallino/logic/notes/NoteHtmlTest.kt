package me.pallino.logic.notes

import me.pallino.data.Note
import me.pallino.data.NoteId
import me.pallino.data.SpaceId
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A note as the page that is printed (and saved as PDF). */
class NoteHtmlTest {
    private fun html(body: String, title: String = "Al mare") = noteHtml(Note(NoteId("n"), SpaceId("s"), title, body))

    @Test
    fun theBlocksAreThereWithNoTitleOverThem() {
        val h = html("# Giorno\n- [x] **pane** e <sale>\n- [ ] latte\n> citazione\n\n```\nx < y\n```")
        // the name is the document's, not a heading of the page
        assertTrue(h.contains("<title>Al mare</title>"))
        assertFalse(h.contains("<h1 class=\"title\">"))
        assertTrue(h.contains("<h1>Giorno</h1>"))
        assertTrue(h.contains("☑ <s><b>pane</b> e &lt;sale&gt;</s>"))
        assertTrue(h.contains("☐ latte"))
        assertTrue(h.contains("<blockquote><p>citazione</p></blockquote>"))
        assertTrue(h.contains("<pre><code>x &lt; y</code></pre>"))
    }

    @Test
    fun aPictureIsAFigureWithItsCaption() {
        val file = "ab" + "0".repeat(62) + ".webp"
        val h = html("![Micio](img/$file)")
        assertTrue(h.contains("<img src=\"img/$file\" alt=\"Micio\"><figcaption>Micio</figcaption>"))
    }

    @Test
    fun noScriptGetsIn() {
        val h = html("<script>alert(1)</script> [x](javascript:alert(1))", title = "<b>t</b>")
        assertFalse(h.contains("<script>"))
        assertFalse(h.contains("javascript:"))
        assertTrue(h.contains("&lt;b&gt;t&lt;/b&gt;"))
    }

}
