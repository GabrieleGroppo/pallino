package me.pallino.logic

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class SpeechLanguagesTest {
    private val enIT = Locale.forLanguageTag("en-IT")
    private val itIT = Locale.forLanguageTag("it-IT")

    @Test
    fun aRegionTheRecognizerDoesntKnowTakesAnother() {
        // "English (Italy)" first, then Italian; English is on the phone, Italian only online
        val c = speechChoices(listOf(enIT, itIT), offline = listOf("en-US"), online = listOf("en-US", "en-GB", "it-IT"))
        assertEquals(
            listOf(SpeechChoice("en-US", true), SpeechChoice("en-US", false), SpeechChoice("it-IT", false)),
            c,
        )
        assertEquals(listOf("en", "it"), c.map { it.language }.distinct())
    }

    @Test
    fun theSameRegionWhenItIsThere() {
        val c = speechChoices(listOf(Locale.forLanguageTag("en-GB")), offline = emptyList(), online = listOf("en-US", "en-GB"))
        assertEquals(listOf(SpeechChoice("en-GB", false)), c)
    }

    @Test
    fun withNothingKnownEachLanguageIsTriedAsItIsThenInItsUsualRegion() {
        val c = speechChoices(listOf(enIT, itIT))
        assertEquals(
            listOf(
                SpeechChoice("en-IT", true), SpeechChoice("en-IT", false), SpeechChoice("en-US", true), SpeechChoice("en-US", false),
                SpeechChoice("it-IT", true), SpeechChoice("it-IT", false),
            ),
            c,
        )
    }

    @Test
    fun aLanguageTheRecognizerLacksIsLeftToGuess() {
        // known lists without Italian: Italian is still tried, as a guess, after English
        val c = speechChoices(listOf(enIT, itIT), offline = listOf("en-US"))
        assertEquals("en-US", c.first().tag)
        assertEquals(listOf("en", "it"), c.map { it.language }.distinct())
    }

    @Test
    fun whatCanBePickedInProfile() {
        assertEquals(listOf("en", "it"), dictationLanguages(listOf(enIT, itIT)))
        // English and Italian are always there; the phone's come first
        assertEquals(listOf("de", "en", "it"), dictationLanguages(listOf(Locale.GERMANY)))
        assertEquals("en", dictationLanguage("", listOf(enIT, itIT))) // nothing picked: the phone's first
        assertEquals("it", dictationLanguage("it", listOf(enIT, itIT)))
    }

    @Test
    fun names() {
        assertEquals("English", speechLanguageName("en"))
        assertEquals("Italiano", speechLanguageName("it"))
    }
}
