package com.gabriele.pallino.logic.notes

import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.sid
import com.gabriele.pallino.logic.extractTasks
import com.gabriele.pallino.logic.noteProjectToken
import com.gabriele.pallino.logic.noteTags
import com.gabriele.pallino.logic.noteTitleFrom
import com.gabriele.pallino.logic.plainText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownReferencesTest {
    private val body = "Read [the guide][docs], [Docs] and [docs][].\nSee [other][missing].\n\n[docs]: https://x.org/guide?a=1&ref=2 \"Guide\""

    @Test
    fun aLinkCanStandForAnAddressWrittenBelow() {
        val refs = noteReferences(body)
        val segs = inlineSegments(body.lines().first(), refs)
        assertEquals(listOf("the guide" to "https://x.org/guide?a=1&ref=2", "Docs" to "https://x.org/guide?a=1&ref=2", "docs" to "https://x.org/guide?a=1&ref=2"),
            segs.filter { it.link != null }.map { it.text to it.link })
        // an id the text doesn't define stays as it is written
        assertEquals("See [other][missing].", inlineSegments(body.lines()[1], refs).joinToString("") { it.text })
        // the definition isn't shown, and its address isn't a project
        assertEquals(listOf(BlockKind.Paragraph, BlockKind.Paragraph), parseBlocks(body).map { it.kind })
        assertNull(noteProjectToken(body))
    }

    @Test
    fun onlyAWebAddressMakesADefinition() {
        // "[note]: words" is words
        assertEquals(BlockKind.Paragraph, parseBlocks("[note]: buy milk").single().kind)
        assertTrue(noteReferences("[note]: buy").links.isEmpty())
        // a definition in a code block is code
        assertTrue(noteReferences("```\n[a]: https://x.org\n```").links.isEmpty())
    }

    @Test
    fun footnotesAreNumberedInTheOrderTheyAreUsed() {
        val text = "First claim[^b], second[^a], again[^b].\n\n[^a]: Source A #research\n[^b]: Source B\n[^c]: Never used"
        val refs = noteReferences(text)
        assertEquals(mapOf("b" to 1, "a" to 2, "c" to 3), refs.footnotes)
        val segs = inlineSegments(text.lines().first(), refs)
        assertEquals(listOf("1", "2", "1"), segs.filter { it.footnote }.map { it.text })
        val notes = parseBlocks(text).filter { it.kind == BlockKind.Footnote }
        assertEquals(listOf("a" to 2, "b" to 1, "c" to 3), notes.map { it.marker to it.level })
        assertEquals("Source A #research", notes.first().text)
        // a footnote's tags count; a mark of one the text doesn't write stays text
        assertEquals(listOf("research"), noteTags(text))
        assertEquals("x[^z]", inlineSegments("x[^z]", refs).joinToString("") { it.text })
    }

    @Test
    fun titlesAndTasksReadTheWordsWithoutMarks() {
        assertEquals("Claim", noteTitleFrom("[^1]: A source\n\nClaim[^1]"))
        assertEquals("Claim", plainText("Claim[^1]"))
        val note = Note(NoteId("n"), sid(0), "N", "Text[^1]\n\n[^1]: Call the editor tomorrow\n[x]: https://x.org/tomorrow")
        assertEquals(listOf("Call the editor"), extractTasks(note, emptyList()).map { it.task.title })
    }
}
