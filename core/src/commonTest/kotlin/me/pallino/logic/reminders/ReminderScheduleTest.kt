package me.pallino.logic.reminders

import me.pallino.logic.add.Reminder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReminderScheduleTest {
    @Test fun noDateMeansOnlyAbsoluteReminders() {
        val rules = listOf(Reminder.At(-1.0), Reminder.Before(30))
        assertEquals(listOf(-1.0), ReminderSchedule.times(null, "4:00 PM", "", false, rules, 0))
        assertEquals(emptyList(), ReminderSchedule.times(0, "4:00 PM", "Luca", false, rules, 0))
        assertEquals(emptyList(), ReminderSchedule.times(0, "4:00 PM", "me", true, rules, 0))
    }

    @Test fun allMinutesOfTheDayWithDuplicatesAndOffsets() {
        for (m in 0 until 1440) {
            val label = "${(m / 60 + 11) % 12 + 1}:${(m % 60).toString().padStart(2, '0')} " +
                if (m < 720) "AM" else "PM"
            val rules = listOf(Reminder.Before(5), Reminder.At(m - 5.0), Reminder.Before(1440))
            assertEquals(listOf(m - 1440.0, m - 5.0), ReminderSchedule.times(0, label, "me", false, rules, 5))
        }
    }

    @Test fun aDeadlineIncludesItsExactMomentAndAnUntimedOneIncludesTheWholeDay() {
        assertFalse(ReminderSchedule.deadlinePassed(0, "12:00 PM", 720.0))
        assertTrue(ReminderSchedule.deadlinePassed(0, "12:00 PM", 720.0, afterMinuteStart = true))
        assertFalse(ReminderSchedule.deadlinePassed(0, "", 1439.0, afterMinuteStart = true))
        assertTrue(ReminderSchedule.deadlinePassed(0, "", 1440.0))
        assertFalse(ReminderSchedule.deadlinePassed(null, "", 1440.0))
    }
}
