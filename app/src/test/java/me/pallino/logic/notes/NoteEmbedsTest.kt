package me.pallino.logic.notes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteEmbedsTest {
    @Test fun aTablesLinesAreReadBack() {
        val table = tableOf("| a | b |\n| :-: | --: |\n| 1 | `p|q` |")!!
        assertEquals(listOf(ColumnAlign.Center, ColumnAlign.End), table.aligns)
        assertEquals(listOf(listOf("1", "`p|q`")), table.rows)
        assertNull(tableOf("words"))
    }

    @Test fun codeAndFormulasAreWrittenWithAPlainKeyboard() {
        val text = "a\n```\ncode\n```\nb\n$$\nx"
        assertFalse(inPlainBlock(text, 0))
        assertTrue(inPlainBlock(text, text.indexOf("code")))
        assertFalse(inPlainBlock(text, text.indexOf("b\n")))
        // one not closed yet too
        assertTrue(inPlainBlock(text, text.length))
    }
}
