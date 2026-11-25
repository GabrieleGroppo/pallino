package com.gabriele.pallino.logic

import com.gabriele.pallino.data.sid
import com.gabriele.pallino.data.tid
import com.gabriele.pallino.data.inDays
import com.gabriele.pallino.data.ME
import com.gabriele.pallino.data.Reminder
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.decodeReminders
import com.gabriele.pallino.data.encodeReminders
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

class ReminderTest {
    // a Wednesday at 10:30
    private val now = LocalDateTime.of(2026, 10, 28, 10, 30)
    private val today = now.toLocalDate()
    private fun at(date: LocalDate, h: Int, m: Int = 0) = Reminder.At(date.atTime(h, m))

    @Test
    fun aDayAPartOfTheDayAndATime() {
        assertEquals(at(today.plusDays(1), 9), parseReminder("tomorrow morning", now))
        assertEquals(at(today.plusDays(1), 10), parseReminder("tomorrow morning at 10:00", now)) // the time wins
        assertEquals(at(today.plusDays(1), 9), parseReminder("tomorrow", now)) // a day alone: its morning
        assertEquals(at(today, 19), parseReminder("evening", now))
        assertEquals(at(today, 21), parseReminder("tonight", now))
        assertEquals(at(today, 18), parseReminder("18:00", now))
        assertEquals(at(today, 18, 30), parseReminder("6:30pm", now))
        // gone already today: the next one
        assertEquals(at(today.plusDays(1), 9), parseReminder("9am", now))
        assertEquals(at(today.plusDays(1), 9), parseReminder("morning", now))
        // a weekday: this week's, or next week's when it has gone by
        assertEquals(at(today.with(TemporalAdjusters.next(DayOfWeek.FRIDAY)), 18), parseReminder("fri 18:00", now))
        assertEquals(at(today.plusDays(7), 9), parseReminder("wed", now))
        assertEquals(at(LocalDate.of(2026, 11, 3), 10), parseReminder("3/11 at 10", now))
    }

    @Test
    fun aDurationCountsBackFromTheTask() {
        assertEquals(Reminder.Before(30), parseReminder("30m", now))
        assertEquals(Reminder.Before(10), parseReminder("10 min", now))
        assertEquals(Reminder.Before(60), parseReminder("1h", now))
        assertEquals(Reminder.Before(2 * 24 * 60), parseReminder("2d", now))
        assertNull(parseReminder("soon", now))
        assertNull(parseReminder("tomorrow soon", now)) // something left that isn't a time

        // typed after ";", as a whole: a time only once it's complete
        assertEquals(at(today, 22, 5), reminderTyped("22:05", now))
        assertNull(reminderTyped("22:0", now))
        assertEquals(Reminder.Before(30), reminderTyped("30m", now))
    }

    @Test
    fun semicolonInATaskIsTheReminderNotTheTasksDate() {
        val p = TaskParse("Call the dentist tomorrow 5pm ;30m #health", now = now)
        assertEquals(listOf(Reminder.Before(30)), p.reminders)
        assertEquals("tomorrow", p.dateWord)
        assertEquals("Call the dentist", p.toTask(sid(0)).title)
        assertTrue("Remind 30 min before" in p.chips)

        // the reminder's day and time are not the task's
        val q = TaskParse("Renew passport by fri ;thu evening", now = now)
        assertEquals(listOf(at(today.with(TemporalAdjusters.next(DayOfWeek.THURSDAY)), 19)), q.reminders)
        assertNull(q.dateWord)
        assertNull(q.time)
        assertEquals("fri", q.deadlineWord)
        assertEquals("Renew passport", q.toTask(sid(0)).title)

        // two of them, and ";" inside a word or on its own means nothing
        assertEquals(2, TaskParse("Dinner fri 8pm ;1h ;fri morning", now = now).reminders.size)
        assertTrue(TaskParse("Read a;b ; then", now = now).reminders.isEmpty())
        assertEquals("Read a;b ; then", TaskParse("Read a;b ; then", now = now).toTask(sid(0)).title)
        // a word that only starts like a reminder stays in the title
        assertEquals("Buy ;mondrian print", TaskParse("Buy ;mondrian print", now = now).toTask(sid(0)).title)
    }

    @Test
    fun whenItGoesOff() {
        val t = Task(tid(1), sid(0), "Dinner", day = today.plusDays(2), time = "8:00 PM")
        assertEquals(today.plusDays(2).atTime(19, 30), reminderTime(Reminder.Before(30), t))
        // no time: counted from the morning; no day: nothing to count from
        assertEquals(today.plusDays(1).atTime(9, 0), reminderTime(Reminder.Before(24 * 60), t.copy(time = "")))
        assertNull(reminderTime(Reminder.Before(30), t.copy(day = null)))
        assertEquals(LocalTime.of(20, 0), timeOf("8:00 PM"))
        assertEquals(LocalTime.of(0, 15), timeOf("12:15 AM"))
    }

    @Test
    fun labelsAndSaving() {
        assertEquals("Tomorrow, 9:00 AM", reminderLabel(at(today.plusDays(1), 9), today))
        assertEquals("1 h 30 min before", reminderLabel(Reminder.Before(90), today))
        assertEquals("1 day before", reminderLabel(Reminder.Before(24 * 60), today))
        assertEquals("At its time", reminderLabel(Reminder.Before(0), today))
        val list = listOf(at(today, 18, 5), Reminder.Before(30))
        assertEquals(list, decodeReminders(encodeReminders(list)))
        assertTrue(decodeReminders("").isEmpty())
    }

    @Test
    fun theBarAboveTheKeyboard() {
        assertEquals("", reminderTokenAtCursor("Call Luca ;", 11))
        assertEquals("tom", reminderTokenAtCursor("Call Luca ;tom", 14))
        assertNull(reminderTokenAtCursor("Call Luca ;tomorrow morning", 27)) // done typing: a space came
        assertNull(reminderTokenAtCursor("a;b", 3))
        val all = reminderSuggestions("", hasDate = true, now = LocalTime.of(10, 0)).map { it.second }
        assertEquals(listOf("10m", "1h", "1d", "evening", "tomorrow morning", "tomorrow evening"), all)
        assertEquals(listOf("tomorrow morning", "tomorrow evening"), reminderSuggestions("tom", hasDate = false).map { it.second })
        // no date: nothing to count back from
        assertTrue(reminderSuggestions("", hasDate = false).none { it.second == "10m" })
        // "at" right after ";fri" is the reminder's time, not a place
        assertTrue(inReminderAtCursor("Call Luca ;fri at ", 18))
        assertTrue(!inReminderAtCursor("Call ;tomorrow about the dinner at ", 35))
    }

    @Test
    fun whatGoesOffAndWhen() {
        val dinner = Task(tid(1), sid(0), "Dinner", day = today.plusDays(1), time = "8:00 PM", reminders = listOf(Reminder.Before(60)))
        val gift = Task(tid(2), sid(0), "Gift", reminders = listOf(at(today, 18))) // no date: only its own reminder
        val call = Task(tid(3), sid(0), "Call", day = today.plusDays(0), time = "5:00 PM", reminders = listOf(Reminder.Before(0))) // the same as at its time
        val done = Task(tid(4), sid(0), "Done", day = today.plusDays(0), time = "6:00 PM", done = true)
        val list = alarms(listOf(dinner, gift, call, done), today, lead = 0)
        assertEquals(
            listOf(Alarm(tid(3), today.atTime(17, 0)), Alarm(tid(2), today.atTime(18, 0)), Alarm(tid(1), today.plusDays(1).atTime(19, 0)), Alarm(tid(1), today.plusDays(1).atTime(20, 0))),
            list,
        )
        // 10 min before instead of at the time; or none
        assertEquals(today.atTime(16, 50), alarms(listOf(call.copy(reminders = emptyList())), today, lead = 10).single().at)
        assertTrue(alarms(listOf(call.copy(reminders = emptyList())), today, lead = null).isEmpty())
    }

    @Test
    fun onlyYoursAndNobodysGoOff() {
        val tasks = listOf(
            Task(tid(1), sid(0), "Mine", day = today, time = "5:00 PM", who = ME),
            Task(tid(2), sid(0), "Luca's", day = today, time = "5:00 PM", who = "Luca", deadline = today.plusDays(1), reminders = listOf(at(today, 16))),
            Task(tid(3), sid(0), "Nobody's", day = today, time = "6:00 PM"),
            Task(tid(4), sid(0), "Luca's, left behind", day = today.minusDays(1), who = "Luca"),
            Task(tid(5), sid(0), "Luca's tomorrow", day = today.plusDays(1), who = "Luca"),
        )
        assertEquals(listOf(Alarm(tid(1), today.atTime(17, 0)), Alarm(tid(3), today.atTime(18, 0))), alarms(tasks, today, lead = 0))
        assertEquals(Summary("Today: 2 tasks", "Mine, Nobody's", listOf("5:00 PM · Mine", "6:00 PM · Nobody's")), morningSummary(tasks, today))
        assertEquals(Summary("Still open today: 2 tasks", "", listOf("Today · Mine", "Today · Nobody's")), eveningSummary(tasks, today))
    }

    @Test
    fun theMorningSummary() {
        // nothing today: it still comes, and says so
        assertEquals("Nothing planned for today", morningSummary(listOf(Task(tid(1), sid(0), "Someday")), today).title)
        val s = morningSummary(
            listOf(
                Task(tid(1), sid(0), "Call the dentist", day = today.plusDays(0), time = "5:30 PM"),
                Task(tid(2), sid(0), "Buy bread", day = today.plusDays(0)),
                Task(tid(3), sid(0), "Pay the bill", day = today.plusDays(-1)),
                Task(tid(4), sid(0), "Renew passport", day = today.plusDays(3), deadline = today.plusDays(1)),
                Task(tid(5), sid(0), "Done already", day = today.plusDays(0), done = true),
                Task(tid(6), sid(0), "Hand in the form", day = today.plusDays(3), deadline = today.plusDays(1), deadlineTime = "12:00 PM"),
            ),
            today,
        )
        assertEquals("Today: 2 tasks", s.title)
        assertEquals("1 overdue · 2 deadlines", s.text)
        assertEquals(
            listOf(
                "5:30 PM · Call the dentist", "Buy bread", "Deadline tomorrow 12:00 PM · Hand in the form",
                "Deadline tomorrow · Renew passport", "Overdue · Pay the bill",
            ),
            s.lines,
        )
        // with the summary on, today's and tomorrow's are among the alarms
        val list = alarms(emptyList(), today, lead = 0, morningAt = LocalTime.of(8, 30), eveningAt = LocalTime.of(21, 0))
        assertEquals(
            listOf(
                Alarm(null, today.atTime(8, 30), AlarmKind.Morning), Alarm(null, today.atTime(21, 0), AlarmKind.Evening),
                Alarm(null, today.plusDays(1).atTime(8, 30), AlarmKind.Morning), Alarm(null, today.plusDays(1).atTime(21, 0), AlarmKind.Evening),
            ),
            list,
        )
    }

    @Test
    fun theEveningSummary() {
        assertEquals("Nothing left for today", eveningSummary(listOf(Task(tid(1), sid(0), "Someday")), today).title)
        val s = eveningSummary(
            listOf(
                Task(tid(1), sid(0), "Water the plants", day = today.plusDays(0)),
                Task(tid(2), sid(0), "Dentist", day = today.plusDays(1), time = "9:00 AM"),
                Task(tid(3), sid(0), "Pay the bill", day = today.plusDays(-2)),
                Task(tid(4), sid(0), "Renew passport", day = today.plusDays(3), deadline = today.plusDays(1)),
                Task(tid(5), sid(0), "Done today", day = today.plusDays(0), done = true),
                Task(tid(6), sid(0), "Pay the rent", day = today.plusDays(3), deadline = today.plusDays(1), deadlineTime = "6:00 PM"),
            ),
            today,
        )
        assertEquals("Still open today: 1 task", s.title)
        assertEquals("1 task tomorrow · 1 overdue · 2 deadlines tomorrow", s.text)
        assertEquals(
            listOf(
                "Today · Water the plants", "Tomorrow 9:00 AM · Dentist", "Deadline tomorrow 6:00 PM · Pay the rent",
                "Deadline tomorrow · Renew passport", "Overdue · Pay the bill",
            ),
            s.lines,
        )
        assertEquals("Tomorrow: 1 task", eveningSummary(listOf(Task(tid(2), sid(0), "Dentist", day = today.plusDays(1))), today).title)
    }
}
