package me.pallino.logic.notes

import me.pallino.data.Note
import me.pallino.data.NoteId
import me.pallino.data.NoteType
import me.pallino.data.sid
import me.pallino.logic.leadingH1Title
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
        assertFalse(hasAutoTitle(note("Meeting", "# Agenda\n- budget")))
    }

    // the web's markdown.test.ts
    @Test fun aHeadingLeadsOnlyOnTheFirstLineWithWords() {
        assertEquals("Project plan", leadingH1Title("# Project plan\nDetails"))
        assertEquals("Bold heading", leadingH1Title("\n  # **Bold** heading #tag\nBody"))
        assertNull(leadingH1Title("Intro line\n# Heading later"))
        assertNull(leadingH1Title("## Second level"))
        assertNull(leadingH1Title("# #only #tags"))
        assertNull(leadingH1Title("#tag\n# Heading"))
        assertNull(leadingH1Title(" \n"))
    }

    @Test fun aTitleFollowsTheHeadingTheNoteStartsWith() {
        val old = note("Agenda", "# Agenda\n- budget")
        fun next(title: String, before: String, after: String) = note(title, before).let { titleFollowingText(it, it.copy(body = after)).title }
        assertEquals("Agenda for Monday", titleFollowingText(old, old.copy(body = "# Agenda for Monday\n- budget")).title)
        // a note that had none takes the one it is given
        assertEquals("Shopping", next("Groceries", "milk\nbread", "# Shopping\nmilk\nbread"))
        // no heading left, or one further down: the name it had
        assertEquals("Agenda", next("Agenda", "# Agenda\n- budget", "Budget"))
        assertEquals("Agenda", next("Agenda", "# Agenda\n- budget", "Intro\n# Budget"))
        // the first words change under it, the name stays
        assertEquals("milk", next("milk", "milk\nbread", "eggs\nmilk\nbread"))
    }

    @Test fun aNoteBeingBegunTakesItsNameAsItIsWritten() {
        var n = note("New note", "")
        for (text in listOf("S", "Shop", "Shopping list", "Shopping list\n- milk", "Our shopping list\n- milk")) n = titleFollowingText(n, n.copy(body = text))
        assertEquals("Shopping list", n.title)
        // an emptied name is taken from the text
        assertEquals("milk", note("", "x\ny").let { titleFollowingText(it, it.copy(body = "milk\ny")) }.title)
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
        // a written title, a title from the first words: all the text shows
        assertNull(titleHeadingLine(note("Meeting", "# Agenda\n- budget")))
        assertNull(titleHeadingLine(note("Buy bread", "Buy bread")))
    }
}

