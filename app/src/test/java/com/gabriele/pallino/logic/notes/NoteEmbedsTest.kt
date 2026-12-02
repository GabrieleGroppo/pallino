package com.gabriele.pallino.logic.notes

import org.junit.Assert.assertEquals
import org.junit.Test

class NoteEmbedsTest {
    private val room: (LiveMarkdown.Embed) -> Int = { 1 }
    private fun embeds(text: String) = LiveMarkdown.of(text, room = room).embeds

    @Test fun aCodeBlockTakesItsNewCodeAndLanguage() {
        val text = "Before\n```kotlin\nval a = 1\n```\nAfter"
        val code = embeds(text).single()
        assertEquals("Before\n```kotlin\nval b = 2\nval c = 3\n```\nAfter", code.rewritten(text, "val b = 2\nval c = 3\n"))
        assertEquals("Before\n```python\nb = 2\n```\nAfter", code.rewritten(text, "b = 2", info = "python"))
        // one that held nothing gets lines of its own
        val empty = "```\n```"
        assertEquals("```\nx\n```", embeds(empty).single().rewritten(empty, "x"))
    }

    @Test fun formulasStayAsTheyWereWritten() {
        val text = "Area \$x^2\$ and\n$$\n\\int f\n$$\n$$ a+b $$"
        val (inline, block, oneLine) = embeds(text)
        assertEquals("Area \$y_1 + 2\$ and\n$$\n\\int f\n$$\n$$ a+b $$", inline.rewritten(text, "y_1\n+ 2"))
        assertEquals("Area \$x^2\$ and\n$$\n\\sum g\n\\cdot h\n$$\n$$ a+b $$", block.rewritten(text, "\\sum g\n\\cdot h"))
        assertEquals("Area \$x^2\$ and\n$$\n\\int f\n$$\n\$\$c\$\$", oneLine.rewritten(text, "c"))
    }

    @Test fun aTableIsWrittenBackWithItsRowsAndColumns() {
        val text = "| a | b |\n| :-: | --: |\n| 1 | 2 |"
        val table = embeds(text).single()
        val read = tableOf(table.source)!!
        val more = read.copy(
            header = read.header + "c",
            aligns = read.aligns + ColumnAlign.Start,
            rows = read.rows + listOf(listOf("x|y", "`p|q`", "\$a|b\$")),
        )
        val written = table.rewritten(text, more.markdown())
        assertEquals("| a | b | c |\n| :-: | --: | --- |\n| 1 | 2 |  |\n| x\\|y | `p|q` | \$a|b\$ |", written)
        // read back as it was meant
        assertEquals(listOf("x|y", "`p|q`", "\$a|b\$"), tableOf(written)!!.rows.last())
    }

    @Test fun aBlockGoesWithItsLineAFormulaAlone() {
        val text = "a \$x\$ b\n```\ncode\n```\nend"
        val (formula, code) = embeds(text)
        assertEquals("a  b\n```\ncode\n```\nend", formula.removed(text))
        assertEquals("a \$x\$ b\nend", code.removed(text))
    }

    @Test fun aTextChangedMeanwhileIsLeftAlone() {
        val text = "```\ncode\n```"
        val code = embeds(text).single()
        val changed = "```\nother\n```"
        assertEquals(changed, code.rewritten(changed, "x"))
        assertEquals(changed, code.removed(changed))
    }

    @Test fun twoDollarsStartAFormula() {
        // alone on its line: a formula of its own lines; after words, one in the line
        assertEquals(0 to true, formulaStarted("$", "\$\$", 2))
        assertEquals(5 to false, formulaStarted("Area $", "Area \$\$", 7))
        // not "$$$", an escaped "$", one in `code`, or the second "$" not just typed
        assertEquals(null, formulaStarted("\$\$", "\$\$\$", 3))
        assertEquals(null, formulaStarted("a \\$", "a \\\$\$", 5))
        assertEquals(null, formulaStarted("`a $", "`a \$\$", 5))
        assertEquals(null, formulaStarted("$", "\$x", 2))
        // after a formula on lines of its own, or in a closed code block
        assertEquals(10 to false, formulaStarted("\$\$\nx\n\$\$\nA $", "\$\$\nx\n\$\$\nA \$\$", 12))
        assertEquals(null, formulaStarted("```\n$\n```", "```\n\$\$\n```", 6))
        // closing a formula being written
        assertEquals(null, formulaStarted("\$\$\nx\n$", "\$\$\nx\n\$\$", 7))
        assertEquals("\$\$\n\\frac{a}{b}\n\$\$", formulaMarkdown("\\frac{a}{b}", block = true))
        assertEquals("\$x y\$", formulaMarkdown("x\ny", block = false))
    }
}
