package com.gabriele.pallino.logic

import com.gabriele.pallino.data.ME
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PeopleSuggestionsTest {
    private val people = listOf("Anna Maria", "Anna Rossi", "Marco")

    @Test fun theAtWordBeforeTheCursorIsWhoIsBeingTyped() {
        assertEquals("mar", personTokenAtCursor("Call @mar", 9))
        assertEquals("", personTokenAtCursor("Call @", 6))
        assertNull(personTokenAtCursor("Call @marco now", 15))
        // an email address isn't a person
        assertNull(personTokenAtCursor("Write to ada@ex", 15))
        assertNull(personTokenAtCursor("Call @@", 7))
    }

    @Test fun rightAfterTheAtYouAndEveryoneAreOffered() {
        assertEquals(listOf(ME to "me", "Anna Maria" to "AnnaMaria", "Anna Rossi" to "AnnaRossi", "Marco" to "Marco"), personSuggestions("", people, "Ada"))
    }

    @Test fun thenThoseWhoseNameOrAWordOfItStartsWithWhatIsTyped() {
        assertEquals(listOf("Marco" to "Marco"), personSuggestions("mar", listOf("Marco", "Luca"), "Ada"))
        // "Maria", the second word of Anna Maria, starts with it too
        assertEquals(listOf("Anna Maria" to "AnnaMaria", "Marco" to "Marco"), personSuggestions("mar", people, "Ada"))
        assertEquals(listOf<Pair<String, String>>(), personSuggestions("zo", people, "Ada"))
    }

    @Test fun youAreOfferedForMeIoAndYourFirstName() {
        assertEquals(ME to "me", personSuggestions("m", people, "Ada").first())
        assertEquals(listOf(ME to "me"), personSuggestions("io", people, "Ada"))
        assertEquals(listOf(ME to "me"), personSuggestions("ad", people, "Ada"))
        // the only one with that first name is written by it
        assertEquals(listOf("Marco" to "Marco"), personSuggestions("marc", listOf("Marco"), ""))
    }
}
