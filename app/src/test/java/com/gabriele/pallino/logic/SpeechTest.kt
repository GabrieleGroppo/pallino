package com.gabriele.pallino.logic

import com.gabriele.pallino.data.sid
import com.gabriele.pallino.data.Reminder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class SpeechTest {
    // a Wednesday at 10:30
    private val now = LocalDateTime.of(2026, 10, 28, 10, 30)
    private fun said(s: String, projects: List<String> = emptyList()) = fromSpeech(s, projects, now)

    @Test
    fun priorityWords() {
        assertEquals("Pagare la bolletta !!!", said("pagare la bolletta è urgente"))
        assertEquals("Call the plumber !!", said("call the plumber it's important"))
        assertEquals("Sistemare la cantina !", said("sistemare la cantina senza fretta"))
        assertEquals("Read the paper !", said("read the paper, not urgent"))
        assertEquals("Riordinare le foto !", said("riordinare le foto non urgente")) // not "urgent"
        assertEquals("Prenotare il volo !!", said("prenotare il volo priorità alta"))
        assertEquals(2, TaskParse(said("call the plumber it's important")).prio)
    }

    @Test
    fun remindMeBecomesTheReminder() {
        assertEquals("Chiamare Luca ;domani mattina", said("chiamare Luca ricordami domani mattina"))
        assertEquals("Dentist tomorrow at 5pm ;30m", said("dentist tomorrow at 5pm remind me 30 minutes before"))
        assertEquals("Cena venerdì alle 20 ;1h", said("cena venerdì alle 20 ricordamelo un'ora prima"))
        assertEquals("Cena venerdì alle 20 ;30m", said("cena venerdì alle 20 ricordamelo mezz'ora prima"))
        assertEquals("Esame lunedì ;1d", said("esame lunedì ricordami il giorno prima"))
        // from now: a time of the clock
        assertEquals("Take the pizza out ;10:50", said("take the pizza out remind me in 20 minutes"))
        assertEquals("Stendere i panni ;11:30", said("stendere i panni ricordami tra un'ora"))
        // "remind me to …" is the task itself
        assertEquals("Call Luca tomorrow", said("remind me to call Luca tomorrow"))
        assertEquals("Comprare il pane", said("ricordami di comprare il pane"))
        // and the parser reads them
        val p = TaskParse(said("chiamare Luca ricordami domani mattina"), now = now)
        assertEquals(listOf(Reminder.At(now.toLocalDate().plusDays(1).atTime(9, 0))), p.reminders)
        assertEquals("Chiamare Luca", p.toTask(sid(0)).title)
    }

    @Test
    fun projectsPeopleAndTags() {
        val projects = listOf("Charity dinner", "Thesis")
        assertEquals("Book the venue &Charity-dinner", said("book the venue for the project charity dinner", projects))
        assertEquals("Scrivere il capitolo 2 &Thesis", said("scrivere il capitolo 2 progetto thesis", projects))
        assertEquals("Comprare la vernice &cantina", said("comprare la vernice nel progetto cantina", projects))
        assertEquals("Charity dinner", TaskParse(said("book the venue project charity dinner", projects)).projectToken?.let(::projectNameFrom))
        assertEquals("Send the menu @Luca", said("send the menu assign to Luca"))
        assertEquals("Mandare il menu @Marta", said("mandare il menu assegna a Marta"))
        assertEquals("Buy tickets #travel", said("buy tickets hashtag travel"))
        assertEquals("Comprare i biglietti #viaggio", said("comprare i biglietti etichetta viaggio"))
    }

    @Test
    fun plainSpeechIsLeftAlone() {
        assertEquals("Go buy some bread tomorrow", said("Go buy some bread tomorrow"))
        assertTrue(said("ricordami").isEmpty())
    }
}
