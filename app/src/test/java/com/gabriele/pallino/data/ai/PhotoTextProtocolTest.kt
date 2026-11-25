package com.gabriele.pallino.data.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** How the cloud's answer for a photo becomes a note's text. */
class PhotoTextProtocolTest {
    @Test
    fun theAnswerIsTheTextWithoutAFenceAroundIt() {
        assertEquals("# Title\nline", PhotoTextProtocol.read("```markdown\n# Title\nline\n```"))
        assertEquals("# Title\nline", PhotoTextProtocol.read("```\r\n# Title\r\nline\r\n```\n"))
        // a fence inside the text is the text's
        assertEquals("Run:\n```\nmake\n```\nthen go", PhotoTextProtocol.read("Run:\n```\nmake\n```\nthen go"))
    }

    @Test
    fun noTextIsNull() {
        assertNull(PhotoTextProtocol.read("NO_TEXT"))
        assertNull(PhotoTextProtocol.read("  NO_TEXT \n"))
        assertNull(PhotoTextProtocol.read(""))
    }
}
