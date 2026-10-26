package com.gabriele.taskapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class DatesTest {
    @Test
    fun daysKeepTheirDatesWhenTheAppStaysOpenPastMidnight() {
        val s = AppStore()
        val t = s.addTask(Task(0, 0, "Call the dentist", day = 0, deadline = 2))
        val inbox = s.addTask(Task(0, 0, "Someday"))
        s.keepDates(LocalDate.now().plusDays(1)) // the next morning
        assertEquals(-1, s.task(t.id)!!.day) // yesterday now: overdue, not "today" again
        assertEquals(1, s.task(t.id)!!.deadline)
        assertNull(s.task(inbox.id)!!.day)
        s.keepDates(LocalDate.now().plusDays(1)) // the same day again: nothing moves
        assertEquals(-1, s.task(t.id)!!.day)
    }
}
