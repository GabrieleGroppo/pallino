package me.pallino.logic.notes

import kotlin.test.Test
import kotlin.test.assertEquals

/** A note's title and text changed on two sides. */
class NoteWordsTest {
    @Test
    fun theTextsAreJoinedAndTheTitleIsOfWhoChangedIt() {
        val base = noteWords("Trip", "Hotel\n\nTickets")
        val here = noteWords("Trip", "Hotel in Rome\n\nTickets")
        val there = noteWords("Trip to Rome", "Hotel\n\nTickets bought")
        for (both in listOf(mergeNoteWords(base, here, there), mergeNoteWords(base, there, here))) {
            assertEquals("Trip to Rome", titleOf(both))
            assertEquals("Hotel in Rome\n\nTickets bought", bodyOf(both))
        }
        assertEquals("Here", titleOf(mergeNoteWords(base, noteWords("Here", ""), noteWords("There", ""))))
    }

    @Test
    fun aNoteWithNoTitleOrNoTextKeepsItsLines() {
        val words = noteWords("", "\nfirst\n")
        assertEquals("", titleOf(words))
        assertEquals("\nfirst\n", bodyOf(words))
        assertEquals("", bodyOf(noteWords("Only a title", "")))
        assertEquals("one two", titleOf(noteWords("one\ntwo", "text")))
        assertEquals(words, mergeNoteWords(words, words, words))
    }
}
