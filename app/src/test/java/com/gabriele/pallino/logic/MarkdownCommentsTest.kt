package com.gabriele.pallino.logic

import com.gabriele.pallino.logic.notes.parseBlocks
import org.junit.Assert.*
import org.junit.Test

class MarkdownCommentsTest {
    @Test fun commentsAreHiddenAndTodoLineNumbersRemainCorrect() {
        val blocks = parseBlocks("<!-- usage\non two lines -->\n**Evento**\n- [ ] %luogo% <!-- private -->")
        assertEquals(listOf(2, 3), blocks.map { it.line })
        assertTrue(blocks[0].text.contains("Evento"))
        assertTrue(blocks[1].text.contains("%luogo%"))
        assertFalse(blocks[1].text.contains("private"))
    }
}
