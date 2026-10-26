package com.gabriele.taskapp.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceTest {
    @Test
    fun oneTaskPerSentenceOrThen() {
        assertEquals(listOf("Call the dentist tomorrow at 5pm"), spokenTasks("call the dentist tomorrow at 5pm"))
        assertEquals(
            listOf("Call the dentist tomorrow", "Buy bread and milk", "Email Luca about the venue"),
            spokenTasks("Call the dentist tomorrow. Buy bread and milk, then email Luca about the venue."),
        )
        assertEquals(listOf("Water the plants", "Book the gym"), spokenTasks("water the plants and then book the gym"))
        // in Italian too, as the phone hears it
        assertEquals(listOf("Chiamare il dentista domani", "Comprare il latte"), spokenTasks("chiamare il dentista domani poi comprare il latte"))
        // "and" alone keeps one task; "then" inside a word doesn't split
        assertEquals(listOf("Buy flowers and a card for Marta"), spokenTasks("buy flowers and a card for Marta"))
        assertEquals(listOf("Read the Athens report"), spokenTasks("read the Athens report"))
        // nothing said, or only noise
        assertTrue(spokenTasks("").isEmpty())
        assertTrue(spokenTasks(" . then .").isEmpty())
    }

    @Test
    fun heardTextGoesAfterWhatIsWritten() {
        assertEquals("Call Luca tomorrow", appendSpoken("Call Luca", "tomorrow"))
        assertEquals("tomorrow", appendSpoken("", " tomorrow "))
        assertEquals("Call Luca", appendSpoken("Call Luca", "  "))
    }
}
