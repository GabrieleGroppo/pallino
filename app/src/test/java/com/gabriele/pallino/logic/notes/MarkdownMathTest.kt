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
import com.gabriele.pallino.logic.noteProjectToken
import com.gabriele.pallino.logic.noteTags
import com.gabriele.pallino.logic.noteTitleFrom
import com.gabriele.pallino.logic.plainText
import com.gabriele.pallino.logic.portableMarkdown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MarkdownMathTest {
    private fun formulas(s: String) = inlineSegments(s).filter { it.math }.map { it.text }

    private fun kinds(s: String) = parseBlocks(s).map { it.kind }

    @Test
    fun aFormulaInALineIsItsLatexWithoutTheMarks() {
        assertEquals(listOf("x^2"), formulas("area: \$x^2\$ m"))
        assertEquals(listOf("a_b", "c_d"), formulas("\$a_b\$ and \$c_d\$"))
        assertEquals(listOf("a*b*c"), formulas("\$a*b*c\$"))
        assertEquals(listOf("x", "y"), formulas("(\$x\$), \$y\$."))
        assertEquals(listOf("\\frac{a}{b}"), formulas("\$\\frac{a}{b}\$"))
        assertEquals(listOf("x"), formulas("the sum \$\$ x \$\$ is"))
    }

    @Test
    fun aDollarInAFormulaIsWrittenWithABackslash() {
        assertEquals(listOf("\\$5"), formulas("\$\\$5\$"))
    }

    @Test
    fun pricesAndVariablesAreWords() {
        listOf(
            "costa 5$", "da \$5 a \$10", "US\$5", "\$5-\$10", "\$100,\$200", "\$100, \$200", "5$ o 6$", "A$ e B$",
            "\$HOME/\$USER", "echo \$A\$B", "\$ x\$", "\$x \$", "\$", "\$\$", "\$\$\$\$", "\$\$ \$\$",
        ).forEach { assertEquals(it, emptyList<String>(), formulas(it)) }
    }

    @Test
    fun anEscapedDollarOpensNothing() {
        assertEquals("\$x\$", inlineSegments("\\\$x\$").joinToString("") { it.text })
        assertEquals(emptyList<String>(), formulas("\\\$x\$"))
    }

    @Test
    fun codeIsCodeAndAFormulaIsAFormula() {
        assertEquals(emptyList<String>(), formulas("`\$x\$`"))
        assertEquals(listOf("`x`"), formulas("\$`x`\$"))
    }

    @Test
    fun aStyleGoesAroundAFormula() {
        val seg = inlineSegments("**\$x\$**").single()
        assertEquals(true, seg.bold && seg.math)
    }

    @Test
    fun aFormulaOnItsLinesIsABlock() {
        val blocks = parseBlocks("Before\n\$\$\nE = mc^2\n\\\\ x\n\$\$\nAfter")
        assertEquals(listOf(BlockKind.Paragraph, BlockKind.Math, BlockKind.Paragraph), blocks.map { it.kind })
        assertEquals("E = mc^2\n\\\\ x", blocks[1].text)
        assertEquals(1, blocks[1].line)
        assertEquals(5, blocks[2].line)
    }

    @Test
    fun aFormulaOnOneLineIsABlockWhenItIsAllTheLine() {
        val block = parseBlocks("  \$\$ x^2 \$\$  ").single()
        assertEquals(BlockKind.Math to "x^2", block.kind to block.text)
        assertEquals(listOf(BlockKind.Paragraph), kinds("see \$\$ x \$\$ here"))
        // two of them on a line are two formulas among words, not one with a "$" in it
        assertEquals(listOf("a", "b"), formulas("\$\$a\$\$ \$\$b\$\$"))
        assertEquals(listOf(BlockKind.Paragraph), kinds("\$\$a\$\$ \$\$b\$\$"))
    }

    @Test
    fun anUnclosedFormulaStaysTextAndWhatIsUnderItKeepsWorking() {
        val note = "\$\$\n- [ ] still a to-do #tag"
        assertEquals(listOf(BlockKind.Paragraph, BlockKind.Todo), kinds(note))
        assertEquals(listOf("tag"), noteTags(note))
        assertEquals(1, NoteStats(note).todos)
    }

    @Test
    fun anEmptyFormulaStaysText() {
        assertEquals(listOf(BlockKind.Paragraph, BlockKind.Paragraph), kinds("\$\$\n\$\$"))
    }

    @Test
    fun aFormulaInACodeBlockIsCode() {
        assertEquals(listOf(BlockKind.Code), kinds("```\n\$\$\nx\n\$\$\n```"))
        assertEquals(listOf(BlockKind.Math), kinds("\$\$\n```\n\$\$\n"))
    }

    @Test
    fun aCommentInAFormulaIsPartOfIt() {
        assertEquals("a <!-- b --> c", parseBlocks("\$\$\na <!-- b --> c\n\$\$").single().text)
    }

    @Test
    fun aListNoteReadsEachLineAsAnItem() {
        assertEquals(listOf("\$\$", "x", "\$\$"), listItems("\$\$\nx\n\$\$").map { it.text })
    }

    @Test
    fun whatIsInAFormulaIsNoTagProjectToDoOrTitle() {
        val note = "\$#a &b\$ #real\n\$\$\n#c &d\n- [ ] not a to-do\n\$\$"
        assertEquals(listOf("real"), noteTags(note))
        assertNull(noteProjectToken("\$x &y\$"))
        assertNull(noteProjectToken("\$\$\na &b\n\$\$"))
        assertEquals(0, NoteStats(note).todos)
        assertEquals("Words", noteTitleFrom("\$\$\nx^2\n\$\$\nWords"))
    }

    @Test
    fun aTitleOrATaskHasTheFormulasLatex() {
        assertEquals("Where x^2 grows", noteTitleFrom("Where \$x^2\$ grows"))
        assertEquals("Where x^2 grows", plainText("Where \$x^2\$ grows"))
    }

    @Test
    fun extractTasksLeavesFormulasAlone() {
        val note = Note(NoteId("n"), sid(0), "Math", "\$\$\nrun tomorrow at 9 !!\n- [ ] in a formula\n\$\$\n- [ ] Ship it")
        assertEquals(listOf("Ship it"), extractTasks(note, emptyList()).map { it.task.title })
    }

    @Test
    fun enterInAFormulaIsOnlyANewLine() {
        val text = "\$\$\n- a"
        val old = TextFieldValue(text, TextRange(text.length))
        assertEquals("$text\n", continueLists(old, TextFieldValue("$text\n", TextRange(text.length + 1))).text)
    }

    @Test
    fun aMergeKeepsAFormulaWhole() {
        val keep = Note(NoteId("k"), sid(0), "A", "x\n=\ny")
        val other = Note(NoteId("o"), sid(0), "B", "\$\$\nx\n=\ny\n\$\$")
        assertEquals("x\n=\ny\n\n## B\n\$\$\nx\n=\ny\n\$\$", mergeNotes(keep, other).body)
    }

    @Test
    fun exportingLeavesFormulasAsTheyAreWritten() {
        assertEquals("\$a_b_c\$ _", portableMarkdown("\$a_b_c\$ _"))
        assertEquals("\$\$\n_a_\n\$\$", portableMarkdown("\$\$\n_a_\n\$\$"))
    }

    @Test
    fun proseOnlyBlanksFormulasAndKeepsLinesAndPlaces() {
        assertEquals("      #a", proseOnly("\$x#y\$ #a"))
        assertEquals("  \n \n  \n#a", proseOnly("\$\$\nx\n\$\$\n#a"))
    }

    @Test
    fun aBarInAFormulaDoesntEndACell() {
        val rows = parseBlocks("| a | b |\n|---|---|\n| \$|x|\$ | \$\\|y\\|\$ |\n| \$5 | \$6 |").single().table!!.rows
        assertEquals(listOf("\$|x|\$", "\$\\|y\\|\$"), rows[0])
        assertEquals(listOf("\$5", "\$6"), rows[1])
    }
}
