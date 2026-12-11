package com.gabriele.pallino.logic.notes

import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.NoteType
import com.gabriele.pallino.data.sid
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteTitleTest {
    private fun note(title: String, body: String, type: NoteType = NoteType.Note) = Note(NoteId("n-1"), sid(0), title, body, type = type)

    @Test fun aTitleIsTheTextsWhenItIsTheOneTheTextGives() {
        assertTrue(hasAutoTitle(note("Agenda", "# Agenda\n- budget")))
        assertTrue(hasAutoTitle(note("Buy bread", "Buy bread")))
        assertTrue(hasAutoTitle(note("milk, bread", "- [ ] milk\n- [ ] bread", NoteType.List)))
        assertFalse(hasAutoTitle(note("Meeting", "# Agenda\n- budget")))
    }

    @Test fun aTitleTakenFromTheTextFollowsIt() {
        val old = note("Agenda", "# Agenda\n- budget")
        assertEquals("Agenda for Monday", titleFollowingText(old, old.copy(body = "# Agenda for Monday\n- budget")).title)
        // no heading left: the first words
        assertEquals("Budget", titleFollowingText(old, old.copy(body = "Budget")).title)
    }

    @Test fun aWrittenTitleStays() {
        val old = note("Meeting", "# Agenda")
        assertEquals("Meeting", titleFollowingText(old, old.copy(body = "# Other")).title)
        // one written now, over one taken from the text, stays too
        val auto = note("Agenda", "# Agenda")
        assertEquals("Mine", titleFollowingText(auto, auto.copy(title = "Mine", body = "# Other")).title)
    }

    @Test fun theHeadingThatNamesTheNoteIsNotRepeated() {
        assertEquals(1, titleHeadingLine(note("Agenda", "#work\n# Agenda\n- budget")))
        // further down too: it is the title
        assertEquals(2, titleHeadingLine(note("Agenda", "Wednesday\n\n# Agenda\n# Budget")))
        // a written title, a title from the first words, a list: all the text shows
        assertNull(titleHeadingLine(note("Meeting", "# Agenda\n- budget")))
        assertNull(titleHeadingLine(note("Buy bread", "Buy bread")))
        assertNull(titleHeadingLine(note("milk", "- milk", NoteType.List)))
    }

    @Test fun aListBecomesANoteWithItsTitleAsAHeading() {
        val named = listAsNote(note("Groceries", "- [ ] milk\n- [ ] bread", NoteType.List))
        assertEquals(note("Groceries", "# Groceries\n\n- [ ] milk\n- [ ] bread"), named)
        assertTrue(hasAutoTitle(named))
        // a title taken from the items adds nothing: the name is taken from the text, as any note's
        val untitled = listAsNote(note("milk, bread", "- [ ] milk\n- [ ] bread", NoteType.List))
        assertEquals(NoteType.Note to "- [ ] milk\n- [ ] bread", untitled.type to untitled.body)
        assertTrue(hasAutoTitle(untitled))
        // a note stays as it is
        val text = note("Plan", "Words")
        assertEquals(text, listAsNote(text))
    }
}

