package com.gabriele.pallino.logic.notes

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.sid
import com.gabriele.pallino.logic.NoteStats
import com.gabriele.pallino.ui.notes.continueLists
import com.gabriele.pallino.logic.extractTasks
import com.gabriele.pallino.logic.listItems
import com.gabriele.pallino.logic.mergeNotes
import com.gabriele.pallino.logic.noteTags
import com.gabriele.pallino.logic.noteTitleFrom
import com.gabriele.pallino.logic.portableMarkdown
import com.gabriele.pallino.logic.stripProjects
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownCodeTest {
    private val note = "Setup\n```bash\n# install\n  make all   # twice\n- [ ] not a to-do\n```\n- [ ] Real to-do #ops"

    @Test
    fun aFencedBlockIsOneCodeBlockWithItsLanguage() {
        val blocks = parseBlocks(note)
        assertEquals(listOf(BlockKind.Paragraph, BlockKind.Code, BlockKind.Todo), blocks.map { it.kind })
        val code = blocks[1]
        assertEquals("bash", code.marker)
        assertEquals("# install\n  make all   # twice\n- [ ] not a to-do", code.text)
        // the to-do after it keeps its own line
        assertEquals(1, code.line)
        assertEquals(6, blocks[2].line)
    }

    @Test
    fun fencesOfTildesLongerOnesAndInAListItem() {
        assertEquals("a\n```\nb", parseBlocks("````\na\n```\nb\n````").single().text)
        assertEquals("x = 1", parseBlocks("~~~py\nx = 1\n~~~").single().text)
        // in a list item the fence's indent is not the code's
        assertEquals("val a = 1\n  b()", parseBlocks("- step\n  ```kotlin\n  val a = 1\n    b()\n  ```")[1].text)
        // ```js``` on one line is code in a line, not a fence
        assertEquals(BlockKind.Paragraph, parseBlocks("```js```").single().kind)
    }

    @Test
    fun aFenceNotClosedIsText() {
        // while the block is being written, what is under it stays as it was: #tags, to-dos
        val writing = "```\n- [ ] Buy milk #home"
        assertEquals(listOf(BlockKind.Paragraph, BlockKind.Todo), parseBlocks(writing).map { it.kind })
        assertEquals(listOf("home"), noteTags(writing))
        assertEquals(1, NoteStats(writing).todos)
    }

    @Test
    fun commentsInCodeAreCode() {
        val blocks = parseBlocks("<!-- hidden -->\n```html\n<!-- shown -->\n```")
        assertEquals("<!-- shown -->", blocks.single().text)
    }

    @Test
    fun whatIsInACodeBlockIsNeitherTagsToDosHeadingsNorTasks() {
        assertEquals(listOf("ops"), noteTags(note + "\n```c\n#include <stdio.h>\nint *p = &x;\n```"))
        assertEquals(1, NoteStats(note).todos)
        assertTrue(!NoteStats("```\n# not a heading\n```").hasHeading)
        val withDates = Note(NoteId("n"), sid(0), "Deploy", "```\ncron: run tomorrow at 9 !!\n- [ ] in code\n```\n- [ ] Ship it")
        assertEquals(listOf("Ship it"), extractTasks(withDates, emptyList()).map { it.task.title })
        // a title taken from the text skips the code: the "# install" in it is a comment
        assertEquals("Real title", noteTitleFrom("```bash\n# install\n```\n# Real title"))
        assertEquals("Then words", noteTitleFrom("```\ncode\n```\nThen words"))
    }

    @Test
    fun codeKeepsItsSpacesAndMarks() {
        assertEquals("Plan\n```\nx   = &y\n```", stripProjects("Plan &home\n```\nx   = &y\n```"))
        assertEquals("a\n```\n==b== _c_\n```", portableMarkdown("==a==\n```\n==b== _c_\n```"))
    }

    @Test
    fun enterInCodeIsOnlyANewLine() {
        fun enter(text: String): String {
            val old = TextFieldValue(text, TextRange(text.length))
            return continueLists(old, TextFieldValue("$text\n", TextRange(text.length + 1))).text
        }
        assertEquals("- milk\n- ", enter("- milk"))
        // in a block being written (not closed yet) and in a closed one
        assertEquals("```yaml\n- milk\n", enter("```yaml\n- milk"))
        val closed = "```\n- a\n```"
        val old = TextFieldValue(closed, TextRange(7))
        assertEquals("```\n- a\n\n```", continueLists(old, TextFieldValue("```\n- a\n\n```", TextRange(8))).text)
    }

    @Test
    fun mergingKeepsTheOtherNotesCodeWhole() {
        val keep = Note(NoteId("k"), sid(0), "A", "fun a() {\n}")
        val other = Note(NoteId("o"), sid(0), "B", "```\nfun b() {\n}\n```")
        assertEquals("fun a() {\n}\n\n## B\n```\nfun b() {\n}\n```", mergeNotes(keep, other).body)
    }

    @Test
    fun aListReadsEveryLineAsAnItem() {
        assertEquals(listOf("```", "milk", "```"), listItems("- ```\n- milk\n- ```").map { it.text })
        assertEquals(3, listItems("```\nmilk\n```").size)
    }
}
