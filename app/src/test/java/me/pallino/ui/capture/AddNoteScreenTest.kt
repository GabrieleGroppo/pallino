package me.pallino.ui.capture

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.junit4.createComposeRule
import me.pallino.ui.notes.AddNote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/** A note of Add is written as on its page: "/", tables in their cells, callouts, lists. The web's, in its Add. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class AddNoteScreenTest {
    @get:Rule val rule = createComposeRule()

    @Test fun slashListsTheBlocksOfANoteHereToo() {
        val add = AddNote(rule)
        assertEquals("# ", add.text)
        add.type("Trip\n\n/")
        assertTrue(add.has("Blocks") && add.has("Heading 2"))
        assertFalse("tasks are put in a saved note", add.has("New task") || add.has("Attach task"))
        add.type("date").choose("Date")
        assertEquals("# Trip\n\n${LocalDate.now()}", add.text)
        add.type("\n/table").choose("Table").type("City").press(Key.Tab).type("Days")
        assertEquals("Header, column 2", add.writtenIn)
        assertTrue(add.text, "| City | Days |\n| --- | --- |" in add.text)
        assertEquals(add.text, add.state.body.text)
    }

    @Test fun aNewCalloutKeepsAPasteOfSeveralLines() {
        val add = AddNote(rule)
        add.replace("").type("/callout").choose("Callout").type("First")
        add.paste("one\ntwo")
        assertTrue(add.text, "> Firstone\n> two" in add.text)
        add.undo()
        assertTrue(add.text, add.text.trimEnd().endsWith("> First"))
    }

    @Test fun listsGoOnWithNoButtonsBesideThem() {
        val add = AddNote(rule)
        add.replace("").type("- [ ] milk\ntea\n\nout")
        assertEquals("- [ ] milk\n- [ ] tea\nout", add.text)
        assertFalse(add.has("0/2"))
        assertFalse(add.has("Edit the list"))
        repeat(20) { add.press(Key.Z, with = Key.CtrlLeft) }
        assertEquals("", add.text)
    }
}
