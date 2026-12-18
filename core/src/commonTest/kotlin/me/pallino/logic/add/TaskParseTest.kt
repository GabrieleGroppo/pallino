package me.pallino.logic.add

import me.pallino.logic.recurrence.RepeatUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Run the same language and text-edit cases on JVM and JS. Day zero is Thursday, January 1st, 1970. */
class TaskParseTest {
    private val calendar = AddCalendar(
        yearOf = { 1970 },
        dateOf = { _, _, _ -> error("These examples need no numeric dates") },
        dateLabel = { "day $it" },
        weekdayName = { "weekday $it" },
    )

    private fun read(text: String, places: List<String> = emptyList()) =
        TaskParse(text, places, 10 * 60.0, calendar, DayParts(600, 960, 1170))

    @Test fun italianTextAndOffsets() {
        val text = "📞 Chiamare domani sera !!! #docs @io ~1h30 ;15m"
        val p = read(text)
        assertEquals("📞 Chiamare", p.title)
        assertEquals(1, p.day)
        assertEquals("19:30", p.time)
        assertEquals(1, p.prio)
        assertEquals("me", p.assignedTo)
        assertEquals(90, p.duration)
        assertEquals(listOf(Reminder.Before(15)), p.reminders)
        assertEquals("domani", text.substring(p.marks.single { it.first == TaskMark.Day }.second))
    }

    @Test fun deadlineIsIndependentOfTheScheduledDay() {
        val p = read("Send report tomorrow at 5pm by next monday")
        assertEquals(1, p.day)
        assertEquals(4, p.deadlineDay)
        assertEquals("5:00 PM", formatTime(p.time!!))
        assertEquals("Send report tomorrow at 5pm by friday", p.withDeadline("friday"))
        assertNull(read("Send report by friday").day)
    }

    @Test fun recurringTaskAndEdits() {
        val p = read("Sport ogni lunedì sera")
        assertEquals(RepeatUnit.Week, p.recurrence?.unit)
        assertEquals(4, p.day)
        assertEquals("Sport every day sera", p.withRepeat("every day"))
        assertEquals("Sport", p.withRepeat(null))
    }

    @Test fun placesAreLiteralAndInvalidRemindersArePreserved() {
        assertEquals("Studio (A)", read("Work at Studio (A)", listOf("Studio", "Studio (A)")).locVal)
        assertEquals("Hand in homework", read("Hand in homework").title)
        assertEquals("Pay ;18:75", read("Pay ;18:75").title)
        assertEquals("Pay ;999999999d", read("Pay ;999999999d").title)
        assertEquals(listOf(Reminder.At(1980.0)), read("Pay ;9am").reminders)
    }
}
