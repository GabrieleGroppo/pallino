package com.gabriele.pallino.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId

class DatesTest {
    @Test
    fun datesStayTheSameWhenTheAppStaysOpenPastMidnight() {
        val day = LocalDate.of(2026, 11, 1)
        val s = AppStore(clock = Clock.fixed(day.atTime(23, 30).atZone(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault()))
        val t = s.addTask(Task(tid(0), sid(0), "Call the dentist", day = day, deadline = day.plusDays(2)))
        val inbox = s.addTask(Task(tid(0), sid(0), "Someday"))
        assertEquals(day, s.today)
        s.refreshToday(day.plusDays(1)) // the next morning
        assertEquals(day.plusDays(1), s.today)
        assertEquals(day, s.task(t.id)!!.day) // yesterday now: overdue, not "today" again
        assertEquals(day.plusDays(2), s.task(t.id)!!.deadline)
        assertNull(s.task(inbox.id)!!.day)
    }

    @Test
    fun tomorrowCountsFromTheClock() {
        val day = LocalDate.of(2026, 11, 1)
        val s = AppStore(clock = Clock.fixed(day.atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault()))
        val overdue = s.addTask(Task(tid(0), sid(0), "Late", day = day.minusDays(3)))
        s.moveToTomorrow(overdue.id)
        assertEquals(day.plusDays(1), s.task(overdue.id)!!.day)
    }
}
