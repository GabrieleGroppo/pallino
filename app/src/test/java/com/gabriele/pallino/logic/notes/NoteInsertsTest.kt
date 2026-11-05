package com.gabriele.pallino.logic.notes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the quick toggles of a note or a list put in its text or its title. */
class NoteInsertsTest {
    @Test fun aWordIsPutAtTheCursorWithASpaceBeforeIt() {
        assertEquals(TextEdit("Call on 2026-11-05", 18), insertWord("Call on", 7, 7, "2026-11-05"))
        assertEquals(TextEdit("x", 1), insertWord("", 0, 0, "x"))
        assertEquals(TextEdit("a\nd", 3), insertWord("a\n", 2, 2, "d"))
        // what is selected goes
        assertEquals(TextEdit("On 2026-11-05!", 13), insertWord("On someday!", 3, 10, "2026-11-05"))
        // a cursor past the end stays in the text
        assertEquals(TextEdit("ab", 2), insertAt("a", 5, 9, "b"))
    }

    @Test fun aTemplateGoesOnALineOfItsOwn() {
        assertEquals(TextEdit("Intro\n## Agenda", 15), insertBlock("Intro", 5, 5, "## Agenda"))
        assertEquals(TextEdit("## Agenda", 9), insertBlock("", 0, 0, "## Agenda"))
        assertEquals(TextEdit("Intro\n## Agenda", 15), insertBlock("Intro\n", 6, 6, "## Agenda"))
    }

    @Test fun aToDoStartsOnTheCursorsLineWhenItIsEmptyElseOnTheNext() {
        assertEquals(TextEdit("- [ ] ", 6), startLine("", 0, "- [ ] "))
        assertEquals(TextEdit("Shopping\n- [ ] ", 15), startLine("Shopping", 3, "- [ ] "))
        assertEquals(TextEdit("a\n- [ ] \nb", 8), startLine("a\n\nb", 2, "- [ ] "))
        assertEquals(TextEdit("a\n- [ ] \nb", 8), startLine("a\nb", 1, "- [ ] "))
    }

    @Test fun aNoteTagGoesWhereTheAppWritesTags() {
        assertEquals("#x", withTagLine("", "x"))
        assertEquals("Notes\n\n#x", withTagLine("Notes\n", "x"))
        assertEquals("Notes\n\n#a #b", withTagLine("Notes\n\n#a", "b"))
        assertEquals("Notes #x", withTagLine("Notes #x", "X"))
        assertTrue(hasTag("Notes #X", "x"))
        assertFalse(hasTag("# Heading", "Heading"))
        // a list's title, since a line would be one more item
        assertEquals("Groceries #home", withTagAtEnd("Groceries ", "home"))
        assertEquals("#home", withTagAtEnd("", "home"))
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
