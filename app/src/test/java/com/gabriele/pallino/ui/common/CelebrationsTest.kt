package com.gabriele.pallino.ui.common

import com.gabriele.pallino.data.PERSONAL
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.tid
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset

class CelebrationsTest {
    private val clock = Clock.fixed(Instant.parse("2026-11-25T10:15:00Z"), ZoneOffset.UTC)
    private fun task(prio: Int) = Task(tid(prio), PERSONAL, "Priority $prio", prio = prio)

    @Test fun urgentAndHighTasksGetTheRocketsTheOthersConfetti() {
        val c = Celebrations(clock)
        val rockets = (1..4).map { c.taskDone(task(it)); c.current.value!!.rockets }
        assertEquals(listOf(true, true, false, false), rockets)
    }

    @Test fun eachCelebrationIsNewAndGoesOnceShown() {
        val c = Celebrations(clock)
        c.taskDone(task(4))
        val first = c.current.value!!
        c.taskDone(task(4))
        val second = c.current.value!!
        assertTrue(second.id != first.id)
        // an old one shown leaves the new one
        c.shown(first.id)
        assertEquals(second, c.current.value)
        c.shown(second.id)
        assertNull(c.current.value)
    }

    @Test fun itKnowsWhenTheLastTaskWasDone() {
        val c = Celebrations(clock)
        assertNull(c.lastDone.value)
        c.taskDone(task(3))
        assertEquals(LocalDateTime.of(2026, 11, 25, 10, 15), c.lastDone.value)
    }
}
