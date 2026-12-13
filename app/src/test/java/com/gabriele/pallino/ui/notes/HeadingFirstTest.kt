package com.gabriele.pallino.ui.notes

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A new note on Add starts with its title, a heading: alone, it is still nothing written. */
class HeadingFirstTest {
    @Test fun theHeadingAloneIsNothingWritten() {
        assertTrue(noteTextEmpty(""))
        assertTrue(noteTextEmpty(NEW_NOTE_START))
        assertTrue(noteTextEmpty("#  \n"))
        assertFalse(noteTextEmpty("# Meeting"))
        assertFalse(noteTextEmpty("##"))
        assertFalse(noteTextEmpty("words"))
    }
}
