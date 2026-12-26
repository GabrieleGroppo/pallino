package me.pallino.logic.pool

import me.pallino.data.SpaceId
import me.pallino.data.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.random.Random

/** What the sheet of a task writes with a tap, in whatever order things are tapped. */
class PoolLinePutTest {
    private val now = LocalDateTime.of(2026, 12, 23, 10, 0)
    private fun line(text: String) = PoolLine(text, now)
    private fun read(text: String): Task = line(text).task(SpaceId(""))

    private val taps: Map<String, (PoolLine) -> String> = mapOf(
        "day" to { l -> l.put { withDay("tomorrow") } },
        "time" to { l -> l.put { withTime("18:00").hourAlone() } },
        "priority" to { l -> l.put { withPriority(2) } },
        "duration" to { l -> l.put { withDuration("1h") } },
        "repeat" to { l -> l.put { withRepeat("every week") } },
        "deadline" to { l -> l.put(deadline = "28/12" to null) },
        "reminder" to { l -> l.put(reminder = "30m") },
        "project" to { l -> l.put { inProject("thesis") } },
        "person" to { l -> l.put { withPerson("luca") } },
    )

    @Test fun everythingTappedIsThereInAnyOrder() {
        // an hour goes with a day, which is tapped first; the rest as it comes
        repeat(300) { seed ->
            val order = listOf("day") + (taps.keys - "day").shuffled(Random(seed))
            val text = order.fold("Send the draft at Roma") { t, tap -> taps.getValue(tap)(line(t)) }
            val t = read(text)
            val said = "$order: $text"
            assertEquals(said, "Send the draft", t.title)
            assertEquals(said, LocalDate.of(2026, 12, 24) to "18:00", t.day to t.time.let { me.pallino.logic.timeOf(it)?.toString() })
            assertEquals(said, LocalDate.of(2026, 12, 28) to "", t.deadline to t.deadlineTime)
            assertEquals(said, listOf(2, 60L, "Roma", 1), listOf(t.prio, t.duration?.toMinutes(), t.location, t.reminders.size))
            assertTrue(said, t.recurrence != null)
            assertEquals(said, "thesis" to "luca", line(text).name to line(text).who)
        }
    }

    @Test fun whatWasTappedIsTakenAwayAlone() {
        val all = taps.values.fold("Send the draft at Roma") { t, tap -> tap(line(t)) }
        val l = line(all)
        assertEquals(null, read(l.put(deadline = null)).deadline)
        assertEquals(0, read(l.put(reminder = null)).reminders.size)
        assertEquals(null, read(l.put { withRepeat(null) }).recurrence)
        assertEquals(null, read(l.put { withoutDuration() }).duration)
        assertEquals(null, line(l.put { inProject(null) }).name)
        listOf(l.put(deadline = null), l.put(reminder = null), l.put { withoutDuration() }).forEach { assertEquals("Send the draft" to "18:00", read(it).title to me.pallino.logic.timeOf(read(it).time)?.toString()) }
    }
}
