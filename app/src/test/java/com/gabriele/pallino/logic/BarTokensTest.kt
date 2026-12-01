package com.gabriele.pallino.logic

import com.gabriele.pallino.logic.notes.TextEdit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** What a shortcut of a task's bar writes to start a token (";", "~", "#"…), and takes back when nothing follows it. */
class BarTokensTest {
    @Test fun aTagBeingTypedIsWhatFollowsItsHash() {
        assertEquals("wo", tagTokenAtCursor("Call Bob #wo", 12))
        assertEquals("", tagTokenAtCursor("Call Bob #", 10))
        assertNull(tagTokenAtCursor("Call Bob #work now", 18))
        // C# isn't a tag
        assertNull(tagTokenAtCursor("Learn C#", 8))
    }

    @Test fun aPrefixIsSetApartFromTheWordsAround() {
        assertEquals(TextEdit("Call Bob ;", 10), startToken("Call Bob", 8, ";"))
        assertEquals(TextEdit("Call Bob ;", 10), startToken("Call Bob ", 9, ";"))
        assertEquals(TextEdit("Call ~ Bob", 6), startToken("Call Bob", 5, "~"))
        assertEquals(TextEdit("Call ~ Bob", 6), startToken("Call Bob", 4, "~"))
        assertEquals(TextEdit("at ", 3), startToken("", 0, "at "))
    }

    @Test fun anEmptyPrefixGoesWithItsSpace() {
        assertEquals(TextEdit("Call Bob", 8), dropEmptyToken("Call Bob ;", 10, ";"))
        assertEquals(TextEdit("Call Bob", 4), dropEmptyToken("Call ~ Bob", 6, "~"))
        assertEquals(TextEdit("Call Bob", 8), dropEmptyToken("Call Bob at ", 12, "at "))
        // something was typed after it: it stays
        assertNull(dropEmptyToken("Call Bob ;fri", 13, ";"))
    }
}
