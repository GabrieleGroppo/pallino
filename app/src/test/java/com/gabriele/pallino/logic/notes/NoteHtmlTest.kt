package com.gabriele.pallino.logic.notes

import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.diagrams.DiagramResult
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A note as the page that is printed (and saved as PDF). */
class NoteHtmlTest {
    private fun html(body: String, title: String = "Al mare") = noteHtml(Note(NoteId("n"), SpaceId("s"), title, body))

    @Test
    fun theTitleAndTheBlocksAreThere() {
        val h = html("# Giorno\n- [x] **pane** e <sale>\n- [ ] latte\n> citazione\n\n| a | b |\n|---|--:|\n| 1 | 2 |\n\n```\nx < y\n```")
        assertTrue(h.contains("<h1 class=\"title\">Al mare</h1>"))
        assertTrue(h.contains("<h1>Giorno</h1>"))
        assertTrue(h.contains("☑ <s><b>pane</b> e &lt;sale&gt;</s>"))
        assertTrue(h.contains("☐ latte"))
        assertTrue(h.contains("<blockquote><p>citazione</p></blockquote>"))
        assertTrue(h.contains("<th style=\"text-align:right\">b</th>"))
        assertTrue(h.contains("<pre><code>x &lt; y</code></pre>"))
    }

    @Test
    fun aPictureIsAFigureWithItsCaptionAndAFormulaItsLatex() {
        val file = "ab" + "0".repeat(62) + ".webp"
        val h = html("![Micio](img/$file)\n\n$$\n\\frac{a}{b}\n$$\n\nArea \$x^2\$")
        assertTrue(h.contains("<img src=\"img/$file\" alt=\"Micio\"><figcaption>Micio</figcaption>"))
        assertTrue(h.contains("<pre class=\"math\">\\frac{a}{b}</pre>"))
        assertTrue(h.contains("<code class=\"math\">x^2</code>"))
    }

    @Test
    fun noScriptGetsIn() {
        val h = html("<script>alert(1)</script> [x](javascript:alert(1))", title = "<b>t</b>")
        assertFalse(h.contains("<script>"))
        assertFalse(h.contains("javascript:"))
        assertTrue(h.contains("&lt;b&gt;t&lt;/b&gt;"))
    }

    @Test
    fun aDiagramIsItsPictureWhenDrawnElseItsCode() {
        val flow = "flowchart TD\n  A --> B"
        val body = "```mermaid\n$flow\n```"
        val drawn = DiagramResult.Drawn(File("/data/cache/diagrams/ab.png"), 120, 300)
        val h = noteHtml(Note(NoteId("n"), SpaceId("s"), "D", body), mapOf(flow to drawn))
        assertTrue(h.contains("<figure class=\"diagram\"><img src=\"file:///data/cache/diagrams/ab.png\" style=\"width:120px\" alt=\"Diagram: flowchart\"></figure>"))
        assertFalse(h.contains("A --&gt; B"))
        assertTrue(html(body).contains("<pre><code>flowchart TD\n  A --&gt; B</code></pre>"))
    }
}
