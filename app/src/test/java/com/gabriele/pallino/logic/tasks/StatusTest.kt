package com.gabriele.pallino.logic.tasks

import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.sid
import com.gabriele.pallino.data.tasks.TaskStatus
import com.gabriele.pallino.data.tid
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class StatusTest {
    private val day = LocalDate.of(2026, 11, 3)
    private val timed = Task(tid(1), sid(0), "Revise chapter 3", day = day, time = "3:00 PM")

    @Test fun aTaskWithADayAndATimeIsInProgressOnItsOwnOnceTheyHaveCome() {
        assertEquals(day.atTime(15, 0), timed.startsAt())
        assertEquals(TaskStatus.Todo, timed.statusAt(day.atTime(14, 59)))
        assertEquals(TaskStatus.InProgress, timed.statusAt(day.atTime(15, 0)))
        assertEquals(TaskStatus.InProgress, timed.statusAt(day.plusDays(2).atTime(9, 0))) // still, until done or moved
        assertTrue(timed.startedOnItsOwn(day.atTime(15, 0)))
        assertFalse(timed.startedOnItsOwn(day.atTime(14, 0)))
    }

    @Test fun aDayAloneOrNoDateStartsOnlyByHand() {
        val dayOnly = Task(tid(2), sid(0), "Buy stamps", day = day)
        val inbox = Task(tid(3), sid(0), "Idea")
        val later = day.plusDays(1).atTime(23, 0)
        assertNull(dayOnly.startsAt())
        assertEquals(TaskStatus.Todo, dayOnly.statusAt(later))
        assertEquals(TaskStatus.Todo, inbox.statusAt(later))
        assertEquals(TaskStatus.InProgress, dayOnly.copy(started = true).statusAt(later))
        assertEquals(TaskStatus.InProgress, inbox.copy(started = true).statusAt(later))
        assertFalse(inbox.copy(started = true).startedOnItsOwn(later))
    }

    @Test fun startedByHandAndDoneComeFirst() {
        val before = day.atTime(9, 0)
        assertEquals(TaskStatus.InProgress, timed.copy(started = true).statusAt(before))
        assertFalse(timed.copy(started = true).startedOnItsOwn(day.atTime(16, 0)))
        assertEquals(TaskStatus.Done, timed.copy(done = true).statusAt(day.atTime(16, 0)))
        assertEquals(TaskStatus.Done, timed.copy(done = true, started = true).statusAt(before))
        assertFalse(timed.copy(done = true).startedOnItsOwn(day.atTime(16, 0)))
    }
}
