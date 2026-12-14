package com.gabriele.pallino.logic

import com.gabriele.pallino.data.sid
import com.gabriele.pallino.data.inDays
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskLanguageTest {
    private val text = "Call the notary tomorrow at 5pm by friday !!! #docs"

    @Test
    fun dateMenuReplacesOnlyTheDay() {
        assertEquals("Call the notary at 5pm by friday !!! #docs next week", TaskParse(text).withDate("next week"))
        assertEquals("next week", TaskParse(TaskParse(text).withDate("next week")).dateWord)
        assertEquals("friday", TaskParse(TaskParse(text).withDate("next week")).deadlineWord)
    }

    @Test
    fun personOnlyWithNothingBeforeTheAt() {
        assertEquals("luca", TaskParse("Call @luca").who)
        assertEquals("luca", TaskParse("@luca call the caterer").who)
        // an email address is no one: it stays in the title, whole
        val email = TaskParse("email a@b.com about invoice")
        assertNull(email.who)
        assertEquals("Email a@b.com about invoice", email.toTask(sid(0)).title)
        assertEquals("anna", TaskParse("Write to a@b.com @anna").who)
        assertNull(personTokenAtCursor("Write to a@b", 12))
        assertEquals("an", personTokenAtCursor("Write to @an", 12))
    }

    @Test
    fun nextWeekdayIsTheWholeDayAndNeverToday() {
        val monday = java.time.LocalDateTime.of(2026, 12, 14, 9, 0)
        val wednesday = monday.plusDays(2)
        val t = TaskParse("Pay rent next monday", now = monday).toTask(sid(0))
        assertEquals("Pay rent", t.title)
        assertEquals(monday.toLocalDate().plusDays(7), t.day)
        // the coming one when today is another day
        assertEquals(wednesday.toLocalDate().plusDays(5), TaskParse("Pay rent next monday", now = wednesday).toTask(sid(0)).day)
        assertEquals(7, dayOffset("next monday", monday.toLocalDate()))
        assertEquals(4, dayOffset("next fri", monday.toLocalDate()))
        // a weekday alone is still today's
        assertEquals(monday.toLocalDate(), TaskParse("Pay rent monday", now = monday).toTask(sid(0)).day)
        // in Italian, both ways round
        for (written in listOf("Pagare l'affitto lunedì prossimo", "Pagare l'affitto il prossimo lunedì")) {
            val it = TaskParse(written, now = monday).toTask(sid(0))
            assertEquals(written, "Pagare l'affitto", it.title)
            assertEquals(written, monday.toLocalDate().plusDays(7), it.day)
        }
        assertEquals(7, dayOffset("settimana prossima", monday.toLocalDate()))
        // a deadline too
        assertEquals(monday.toLocalDate().plusDays(4), TaskParse("Report by next friday", now = monday).toTask(sid(0)).deadline)
    }

    @Test
    fun aDayThatDoesNotExistStaysInTheTitle() {
        val now = java.time.LocalDateTime.of(2026, 12, 14, 9, 0)
        for (written in listOf("Pay 31/02", "Pay 32/13", "Pay 31/04")) {
            val p = TaskParse(written, now = now)
            assertFalse(written, p.dateSet)
            assertEquals(written, written, p.toTask(sid(0)).title)
            assertNull(written, p.toTask(sid(0)).day)
        }
        assertFalse(TaskParse("Pay by 30/02", now = now).deadlineSet)
        // one that exists is read as before; 29/02 is the next year that has it
        assertEquals(java.time.LocalDate.of(2027, 2, 28), TaskParse("Pay 28/02", now = now).toTask(sid(0)).day)
        assertEquals(java.time.LocalDate.of(2028, 2, 29), TaskParse("Pay 29/02", now = now).toTask(sid(0)).day)
        // a valid day after an impossible one is still found
        assertEquals(java.time.LocalDate.of(2027, 1, 5), TaskParse("Move 31/02 to 5/1", now = now).toTask(sid(0)).day)
    }

    @Test
    fun timeAndRemoval() {
        assertEquals("Call the notary tomorrow by friday !!! #docs at 9am", TaskParse(text).withTime("9am"))
        val cleared = TaskParse(text).withoutDate()
        assertEquals("Call the notary by friday !!! #docs", cleared)
        assertEquals(false, TaskParse(cleared).dateSet)
    }

    @Test
    fun priorityIsExclamationMarks() {
        assertEquals(1, TaskParse(text).prio)
        assertEquals(2, TaskParse("Buy milk !!").prio)
        assertEquals(3, TaskParse("! Buy milk").prio)
        // only on their own: "Hello!" and "p1" mean nothing
        assertNull(TaskParse("Say hello! to Luca").prio)
        assertNull(TaskParse("Buy milk p1").prio)
        assertEquals("Call the notary tomorrow at 5pm by friday #docs !", TaskParse(text).withPrio(3))
        assertNull(TaskParse(TaskParse(text).withPrio(null)).prio)
        assertEquals("Buy milk !!", TaskParse("Buy milk").withPrio(2))
        assertEquals("Call the notary", TaskParse(text).toTask(sid(0)).title)
        assertEquals("!!! Urgent", prioLabel(1))
    }

    @Test
    fun ampersandIsTheProject() {
        val p = TaskParse("Book the venue &charity-dinner tomorrow")
        assertEquals("charity-dinner", p.projectToken)
        assertEquals("Book the venue", p.toTask(sid(0)).title)
        assertEquals(projectKey("Charity dinner"), projectKey(p.projectToken!!))
        // not inside words, and a lone & stays text
        assertNull(TaskParse("R&D budget").projectToken)
        assertNull(TaskParse("Tom & Jerry").projectToken)
        assertNull(TaskParse("Fish &amp; chips").projectToken)
        assertEquals("Book the venue tomorrow &Thesis", p.withProject("Thesis"))
        assertEquals("cha", projectTokenAtCursor("Book &cha", 9))
        assertEquals("", projectTokenAtCursor("Book &", 6))
        assertNull(projectTokenAtCursor("Book &cha now", 13))
        assertEquals("Charity dinner", projectNameFrom("charity-dinner"))
    }

    @Test
    fun knownLocationsCanHaveSpaces() {
        val places = listOf("Main library", "Home")
        val p = TaskParse("Return the books at the main library tomorrow", places)
        assertEquals("Main library", p.locVal)
        assertEquals("Return the books", p.toTask(sid(0)).title)
        assertEquals("Main library", p.toTask(sid(0)).location)
        // without the list, only one word is taken
        assertEquals("Main", TaskParse("Return the books at the main library").locVal)
        assertEquals("Home", TaskParse("Water plants at home", places).locVal)
        assertEquals("li", placeAtCursor("Return the books at the li", 26))
        assertNull(placeAtCursor("Return the books", 16))
        assertEquals("", placeAtCursor("Meet at ", 8))
    }

    @Test
    fun noDateMeansNoDate() {
        assertNull(TaskParse("Buy milk #home").toTask(sid(0)).day) // Inbox, not today
        assertEquals(inDays(0), TaskParse("Buy milk at 6pm").toTask(sid(0)).day) // a time alone means today
        // a deadline is by when, not when: alone, the task has no date
        assertNull(TaskParse("Buy milk by fri").toTask(sid(0)).day)
        assertEquals(inDays(dayOffset("fri")), TaskParse("Buy milk by fri").toTask(sid(0)).deadline)
    }

    @Test
    fun aDeadlineCanHaveATime() {
        val p = TaskParse("Submit the report by fri 5pm #uni")
        assertEquals("fri", p.deadlineWord)
        assertTrue("Deadline Fri · 5pm" in p.chips)
        val t = p.toTask(sid(0))
        assertEquals("Submit the report", t.title)
        assertEquals(inDays(dayOffset("fri")), t.deadline)
        assertEquals("5:00 PM", t.deadlineTime)
        // the deadline's day and time aren't the task's
        assertNull(t.day)
        assertEquals("", t.time)
        assertEquals("5:30 PM", TaskParse("Submit the report by friday at 17:30").toTask(sid(0)).deadlineTime)
        // a time of its own stays the task's; the menus don't touch the deadline's
        val q = TaskParse("Call the notary tomorrow at 9am by next week 6pm")
        assertEquals(inDays(1), q.toTask(sid(0)).day)
        assertEquals("9:00 AM", q.toTask(sid(0)).time)
        assertEquals(inDays(7), q.toTask(sid(0)).deadline)
        assertEquals("6:00 PM", q.toTask(sid(0)).deadlineTime)
        assertEquals("Call the notary tomorrow by next week 6pm at 10am", q.withTime("10am"))
        assertEquals("Call the notary by next week 6pm", q.withoutDate())
        assertEquals("", TaskParse("Study tomorrow by next week 6pm").toTask(sid(0)).time)
        // no time after the deadline: any time that day, as before
        assertEquals("", TaskParse(text).toTask(sid(0)).deadlineTime)
        assertEquals("5:00 PM", TaskParse(text).toTask(sid(0)).time)
    }

    @Test
    fun aTimeAloneIsADeadlineOnTheTasksDay() {
        val t = TaskParse("Buy milk by 5pm").toTask(sid(0))
        assertEquals("Buy milk", t.title)
        assertEquals(inDays(0), t.deadline) // today
        assertEquals("5:00 PM", t.deadlineTime)
        assertNull(t.day)
        assertNull(TaskParse("Buy milk by 5pm").deadlineWord)
        assertTrue("Deadline Today · 5pm" in TaskParse("Buy milk by 5pm").chips)
        val u = TaskParse("Send the form tomorrow by 12:00").toTask(sid(0))
        assertEquals(inDays(1), u.deadline)
        assertEquals("12:00 PM", u.deadlineTime)
        assertEquals(inDays(1), u.day)
        assertEquals("", u.time)
        assertEquals("Send the form", u.title)
        // a number that isn't a time isn't a deadline
        assertFalse(TaskParse("Read 2 chapters by 5").deadlineSet)
    }

    @Test
    fun pickedDateIsUnderstood() {
        val p = TaskParse("Buy milk 3/11")
        assertEquals("3/11", p.dateWord)
        assertEquals("Buy milk", p.toTask(sid(0)).title)
    }
}
