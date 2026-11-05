package com.gabriele.pallino.logic

import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.inDays
import com.gabriele.pallino.data.sid
import com.gabriele.pallino.data.tid
import com.gabriele.pallino.logic.tasks.startsAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalTime

/** "17:75" isn't a time: written, it stays text; already saved, or in a backup, it must not stop the app from opening. */
class ImpossibleTimesTest {
    private fun task(written: String) = TaskParse(written).toTask(sid(0))

    @Test fun aTimeThatDoesNotExistStaysInTheTitle() {
        for (time in listOf("17:75", "5:60", "25:00", "24:00", "99:99", "25pm", "25:00 pm", "25:05pm")) {
            val t = task("Call today $time")
            assertEquals(time, "", t.time)
            assertEquals(time, "Call $time", t.title)
            assertEquals(time, inDays(0), t.day)
        }
    }

    @Test fun atInFrontOfItChangesNothing() {
        val t = task("Meet tomorrow at 25:00")
        assertEquals("", t.time)
        assertEquals("Meet at 25:00", t.title)
        assertEquals(inDays(1), t.day)
    }

    @Test fun inItalianToo() {
        val t = task("Chiama oggi alle 17:75")
        assertEquals("", t.time)
        assertEquals("Chiama alle 17:75", t.title)
    }

    @Test fun aRealTimeAfterAnImpossibleOneIsTheTaskTime() {
        assertEquals("6:30 PM", task("Room 17:75 today at 18:30").time)
    }

    @Test fun theTimesAtTheEdgesExist() {
        mapOf(
            "0:00" to "12:00 AM", "00:30" to "12:30 AM", "9:05 am" to "9:05 AM", "12:00" to "12:00 PM", "12pm" to "12:00 PM",
            "12am" to "12:00 AM", "23:59" to "11:59 PM", "5pm" to "5:00 PM",
        ).forEach { (written, label) -> assertEquals(written, label, task("Call today at $written").time) }
    }

    @Test fun aDeadlineKeepsItsDayWithoutAnImpossibleTime() {
        val t = task("Pay by today 17:75")
        assertEquals(inDays(0), t.deadline)
        assertEquals("", t.deadlineTime)
        assertEquals("Pay 17:75", t.title)
        assertEquals("5:30 PM", task("Pay by today 17:30").deadlineTime)
    }

    @Test fun aTimeAloneThatDoesNotExistIsNoDeadline() {
        val t = task("Pay by 17:75")
        assertNull(t.deadline)
        assertEquals("Pay by 17:75", t.title)
    }

    @Test fun aLabelWithImpossibleMinutesIsNoTime() {
        assertNull(timeOf("5:75 PM"))
        assertNull(timeOf("17:75 PM"))
        assertNull(timeOf("5:60 AM"))
        assertEquals(LocalTime.of(17, 59), timeOf("5:59 PM"))
    }

    private val saved = Task(tid(1), sid(0), "Saved before the fix", day = inDays(0), time = "5:75 PM", deadline = inDays(0), deadlineTime = "5:75 PM")

    /** What runs at every start: the crash that kept the app from opening. */
    @Test fun anImpossibleTimeAlreadySavedLeavesTheAlarmsWorking() {
        assertEquals(inDays(0).atTime(MORNING).minusMinutes(30), alarms(listOf(saved), inDays(0), lead = 30).single().at)
    }

    @Test fun anImpossibleTimeAlreadySavedCountsAsNoTime() {
        assertEquals(inDays(0).atTime(MORNING), taskMoment(saved))
        assertNull(saved.startsAt())
        rank(saved) // Focus reads the deadline's time
    }
}
