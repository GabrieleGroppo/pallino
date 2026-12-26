package me.pallino.logic.notes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What is put in a note's text, and taken out of it. */
class NoteInsertsTest {
    @Test fun aTextIsPutAtTheCursorOrInPlaceOfWhatIsSelected() {
        assertEquals(TextEdit("On 2026-11-05!", 13), insertAt("On someday!", 3, 10, "2026-11-05"))
        // a cursor past the end stays in the text
        assertEquals(TextEdit("ab", 2), insertAt("a", 5, 9, "b"))
    }

    @Test fun aBlockGoesOnALineOfItsOwn() {
        assertEquals(TextEdit("Intro\n## Agenda", 15), insertBlock("Intro", 5, 5, "## Agenda"))
        assertEquals(TextEdit("## Agenda", 9), insertBlock("", 0, 0, "## Agenda"))
        assertEquals(TextEdit("Intro\n## Agenda", 15), insertBlock("Intro\n", 6, 6, "## Agenda"))
    }

    @Test fun aTagIsFoundWhereItIsWritten() {
        assertTrue(hasTag("Notes #X", "x"))
        assertFalse(hasTag("# Heading", "Heading"))
    }

    @Test fun aTagTakenOutLeavesNoGap() {
        assertEquals("Notes\n\n#b", withoutTagWritten("Notes\n\n#a #b", "a"))
        assertEquals("Notes", withoutTagWritten("Notes\n\n#A", "a"))
        assertEquals("  - item here", withoutTagWritten("  - item #a here", "a"))
        // only that tag, not one starting with it
        assertEquals("#ab", withoutTagWritten("#ab #a", "a"))
        assertEquals("Groceries", withoutTagWritten("Groceries #home", "home"))
    }
}
