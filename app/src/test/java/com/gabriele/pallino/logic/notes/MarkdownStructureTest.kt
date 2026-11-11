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
import com.gabriele.pallino.logic.noteTitleFrom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownStructureTest {
    private fun kinds(s: String) = parseBlocks(s).map { it.kind }

    @Test
    fun headingsGoDownToSix() {
        assertEquals(listOf(BlockKind.H1, BlockKind.H2, BlockKind.H3, BlockKind.H3, BlockKind.Paragraph), kinds("# a\n## b\n### c\n###### d\n####### e"))
        assertEquals("d", parseBlocks("###### d").single().text)
        assertTrue(NoteStats("#### Small").hasHeading)
        // a title taken from the text is the first "# ", not a smaller one
        assertEquals("Title", noteTitleFrom("### Section\n# Title"))
    }

    @Test
    fun aLineOfDashesStarsOrUnderscoresIsARule() {
        assertEquals(List(5) { BlockKind.Rule }, kinds("---\n***\n___\n- - -\n *  *  * "))
        // not a rule: two marks, words after them, a bullet, bold
        assertEquals(listOf(BlockKind.Paragraph, BlockKind.Paragraph, BlockKind.Bullet, BlockKind.Paragraph), kinds("--\n--- end\n- item\n***bold***"))
        // a rule is no title
        assertEquals("Words", noteTitleFrom("---\nWords"))
    }

    @Test
    fun plusIsABulletAndAParenthesisANumber() {
        val blocks = parseBlocks("+ milk\n+ [ ] bread\n3) third")
        assertEquals(listOf(BlockKind.Bullet, BlockKind.Todo, BlockKind.Numbered), blocks.map { it.kind })
        assertEquals(listOf("milk", "bread", "third"), blocks.map { it.text })
        assertEquals("3)", blocks[2].marker)
        assertEquals(1, NoteStats("+ [ ] bread").todos)
    }

    @Test
    fun enterGoesOnWithTheSameMark() {
        fun enter(text: String) = continueLists(TextFieldValue(text, TextRange(text.length)), TextFieldValue("$text\n", TextRange(text.length + 1))).text
        assertEquals("+ milk\n+ ", enter("+ milk"))
        assertEquals("1) one\n2) ", enter("1) one"))
        assertEquals("+ [x] done\n+ [ ] ", enter("+ [x] done"))
    }

    @Test
    fun itemsGoAsFarInAsTheirIndentPutsThem() {
        val blocks = parseBlocks("- a\n  - b\n    - c\n      - d\n        - e\n  - f\n- g\n\tx\n    - h")
        val items = blocks.filter { it.kind == BlockKind.Bullet }
        assertEquals(listOf("a", "b", "c", "d", "e", "f", "g", "h"), items.map { it.text })
        // three steps at most; a paragraph ends the list, and the next indented item starts again from the left
        assertEquals(listOf(0, 1, 2, 3, 3, 1, 0, 0), items.map { it.level })
        // four spaces a step works too, and a blank line doesn't end the list
        assertEquals(listOf(0, 1, 2), parseBlocks("1. a\n\n    1. b\n        1. c").map { it.level })
    }

    @Test
    fun listsAndSubtasksStayOneStepDeep() {
        assertEquals(listOf(0, 1, 1), listItems("- a\n  - b\n    - c").map { it.level })
        val note = Note(NoteId("n"), sid(0), "Move", "- [ ] Boxes\n  - [ ] Tape\n    - [ ] Scissors")
        assertEquals(listOf(null, 0, 0), extractTasks(note, emptyList()).map { it.parent })
    }
}
