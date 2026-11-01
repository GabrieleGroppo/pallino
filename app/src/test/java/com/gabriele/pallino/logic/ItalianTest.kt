package com.gabriele.pallino.logic

import com.gabriele.pallino.data.sid
import com.gabriele.pallino.data.inDays
import com.gabriele.pallino.data.Reminder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.TemporalAdjusters

class ItalianTest {
    // a Wednesday at 10:30
    private val now = LocalDateTime.of(2026, 10, 28, 10, 30)
    private val today = now.toLocalDate()
    private fun at(date: LocalDate, h: Int, m: Int = 0) = Reminder.At(date.atTime(h, m))

    @Test
    fun daysTimesAndDeadlines() {
        val p = TaskParse("Chiamare il notaio domani alle 17.30 entro venerdì !!! #docs", now = now)
        assertEquals("domani", p.dateWord)
        assertEquals("5:30 PM", p.toTask(sid(0)).time)
        assertEquals(today.plusDays(1), p.toTask(sid(0)).day)
        assertEquals("venerdì", p.deadlineWord)
        assertEquals("Chiamare il notaio", p.toTask(sid(0)).title)

        assertEquals(inDays(2), TaskParse("Pagare la bolletta dopodomani").toTask(sid(0)).day)
        assertEquals(inDays(7), TaskParse("Rinnovare il passaporto la prossima settimana").toTask(sid(0)).day)
        assertEquals("Rinnovare il passaporto", TaskParse("Rinnovare il passaporto la prossima settimana").toTask(sid(0)).title)
        assertEquals(inDays(0), TaskParse("Cena con Marta stasera").toTask(sid(0)).day)
        // with or without the accent, as typed or as the phone hears it
        assertEquals(inDays(dayOffset("fri")), TaskParse("Palestra venerdi").toTask(sid(0)).day)
        assertEquals(inDays(dayOffset("mon")), TaskParse("Riunione lunedì alle 9").toTask(sid(0)).day)
        assertEquals("9:00 AM", TaskParse("Riunione lunedì alle 9").toTask(sid(0)).time)
    }

    @Test
    fun deadlinesWithATime() {
        val p = TaskParse("Consegnare la relazione entro venerdì alle 12", now = now)
        assertEquals("venerdì", p.deadlineWord)
        assertEquals("Consegnare la relazione", p.toTask(sid(0)).title)
        assertEquals(today.plusDays(dayOffset("fri", today).toLong()), p.toTask(sid(0)).deadline)
        assertEquals("12:00 PM", p.toTask(sid(0)).deadlineTime)
        assertNull(p.toTask(sid(0)).day) // by when, not when
        assertEquals("", p.toTask(sid(0)).time)
        // a time alone: today, or the task's day; an hour from 1 to 6 is in the afternoon, as for a task
        val q = TaskParse("Pagare la bolletta entro le 17", now = now).toTask(sid(0))
        assertEquals(today.plusDays(0), q.deadline)
        assertEquals("5:00 PM", q.deadlineTime)
        assertEquals("Pagare la bolletta", q.title)
        val r = TaskParse("Mandare il modulo domani entro le 5 di pomeriggio", now = now).toTask(sid(0))
        assertEquals(today.plusDays(1), r.deadline)
        assertEquals("5:00 PM", r.deadlineTime)
        assertEquals("Mandare il modulo", r.title)
        assertEquals("6:30 PM", TaskParse("Iscriversi all'esame scadenza lunedì ore 18:30", now = now).toTask(sid(0)).deadlineTime)
        // an hour that doesn't exist isn't the deadline's
        assertEquals("", TaskParse("Consegnare entro venerdì alle 25", now = now).toTask(sid(0)).deadlineTime)
        assertEquals("", TaskParse("Chiamare il notaio domani alle 17.30 entro venerdì !!! #docs", now = now).toTask(sid(0)).deadlineTime)
    }

    @Test
    fun anHourAloneIsInTheAfternoonUnlessSaidOtherwise() {
        assertEquals("5:00 PM", TaskParse("Dentista alle 5").toTask(sid(0)).time)
        assertEquals("5:00 AM", TaskParse("Treno alle 5 di mattina").toTask(sid(0)).time)
        assertEquals("8:00 PM", TaskParse("Cena alle 8 di sera").toTask(sid(0)).time)
        assertEquals("8:00 AM", TaskParse("Lezione alle 8").toTask(sid(0)).time)
        assertEquals("Lezione", TaskParse("Lezione alle 8").toTask(sid(0)).title)
        assertEquals("6:30 PM", TaskParse("Aperitivo alle ore 18:30").toTask(sid(0)).time)
    }

    @Test
    fun knownPlacesWithItalianPrepositions() {
        val places = listOf("Casa", "Main library", "Università")
        assertEquals("Casa", TaskParse("Lavare i piatti a casa", places).toTask(sid(0)).location)
        assertEquals("Università", TaskParse("Consegnare la tesi all'università", places).toTask(sid(0)).location)
        assertEquals("Lavare i piatti", TaskParse("Lavare i piatti a casa", places).toTask(sid(0)).title)
    }

    @Test
    fun remindersInItalian() {
        assertEquals(at(today.plusDays(1), 9), parseReminder("domani mattina", now))
        assertEquals(at(today, 19), parseReminder("stasera", now))
        assertEquals(at(today.plusDays(1), 20), parseReminder("domani sera alle 8", now))
        assertEquals(at(today, 17), parseReminder("alle 5", now)) // the afternoon, as for a task
        assertEquals(at(today.with(TemporalAdjusters.next(DayOfWeek.FRIDAY)), 18), parseReminder("venerdì alle 18", now))
        assertEquals(at(today, 18, 30), parseReminder("ore 18.30", now))
        val t = TaskParse("Chiamare Luca ;domani mattina", now = now)
        assertEquals(listOf(at(today.plusDays(1), 9)), t.reminders)
        assertNull(t.dateWord) // the reminder's day isn't the task's
        assertEquals("Chiamare Luca", t.toTask(sid(0)).title)
        // and in English the part of the day now counts too: 8 in the evening is 20:00
        assertEquals(at(today.plusDays(1), 20), parseReminder("tomorrow evening at 8", now))
        assertEquals(listOf(at(today.plusDays(1), 9)), TaskParse("Call Luca ;tomorrow.", now = now).reminders)
    }
}
