package com.gabriele.pallino.logic

import com.gabriele.pallino.data.Person
import com.gabriele.pallino.data.Reminder
import com.gabriele.pallino.data.RepeatUnit
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.sid
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** What the quick toggles on Add write in a task's text: the same shortcuts as typed, read back by [TaskParse]. */
class TaskTogglesTest {
    private val text = "Call the notary tomorrow at 5pm by friday !!! #docs"

    @Test fun theDeadlineChangesAloneAndKeepsItsTime() {
        val later = TaskParse(text).withDeadline("next week")
        assertEquals("Call the notary tomorrow at 5pm !!! #docs by next week", later)
        assertEquals("next week", TaskParse(later).deadlineWord)
        // the task's own day and time stay
        assertEquals("tomorrow", TaskParse(later).dateWord)
        assertEquals("5:00 PM", TaskParse(later).toTask(sid(0)).time)

        val rent = TaskParse("Pay rent").withDeadline("fri", "18:00")
        assertEquals("Pay rent by fri 18:00", rent)
        val p = TaskParse(rent)
        assertEquals("18:00", p.deadlineAt)
        assertEquals("", p.toTask(sid(0)).time)
        assertEquals("6:00 PM", p.toTask(sid(0)).deadlineTime)
        // a new day keeps the time picked, and a time alone is one on the task's day
        assertEquals("Pay rent by tomorrow 18:00", p.withDeadline("tomorrow", p.deadlineAt))
        assertEquals("Pay rent by 18:00", TaskParse("Pay rent").withDeadline(null, "18:00"))
        assertTrue(TaskParse("Pay rent by 18:00").deadlineSet)

        assertEquals("Call the notary tomorrow at 5pm !!! #docs", TaskParse(text).withDeadline(null))
        assertFalse(TaskParse(TaskParse(text).withDeadline(null)).deadlineSet)
    }

    @Test fun oneReminderTakesThePlaceOfTheOthers() {
        val p = TaskParse("Call Bob tomorrow ;evening ;1d")
        assertEquals("Call Bob tomorrow ;1h", p.withReminder("1h"))
        assertEquals(listOf(Reminder.Before(60)), TaskParse(p.withReminder("1h")).reminders)
        assertEquals("Call Bob tomorrow", p.withReminder(null))
    }

    @Test fun theRepeatKeepsThePartOfTheDayWrittenWithIt() {
        assertEquals(RepeatUnit.Week, TaskParse(TaskParse("Water the plants").withRepeat("every week")).recurrence?.unit)
        val gym = TaskParse("Gym every monday evening")
        assertEquals("Gym every day evening", gym.withRepeat("every day"))
        val daily = TaskParse(gym.withRepeat("every day")).toTask(sid(0))
        assertEquals("Gym", daily.title)
        assertEquals(RepeatUnit.Day, daily.recurrence?.unit)
        assertEquals("9:00 PM", daily.time)
        assertEquals("Gym", gym.withRepeat(null))
        assertEquals("Every weekday", TaskParse(TaskParse("Stand-up").withRepeat("every weekday")).recurrence?.label)
    }

    @Test fun tagsAreAddedOnceAndTakenOut() {
        val p = TaskParse("Buy milk #shop")
        assertEquals("Buy milk #shop #home", p.withTag("home"))
        assertEquals("Buy milk #shop", p.withTag("SHOP"))
        assertEquals("Buy milk", p.withoutTag("Shop"))
        // past the three a task keeps, a tag is still written, and can be taken out
        val many = TaskParse("Plan #a #b #c #d")
        assertEquals(listOf("a", "b", "c"), many.tags)
        assertEquals(listOf("a", "b", "c", "d"), many.tagsWritten)
        assertEquals("Plan #a #b #c", many.withoutTag("d"))
    }

    @Test fun thePersonAndThePlaceAreReplaced() {
        val p = TaskParse("Call the notary @luca")
        assertEquals("Call the notary @Anna", p.withPerson("Anna"))
        assertEquals("Call the notary", p.withPerson(null))

        val places = listOf("Main library")
        val study = TaskParse("Study at home tomorrow", places)
        assertEquals("Study tomorrow at Main library", study.withPlace("Main library"))
        assertEquals("Main library", TaskParse(study.withPlace("Main library"), places).locVal)
        assertEquals("Study tomorrow", study.withPlace(null))
        // a time after "at" is no place
        assertEquals("Meet at 5pm at office", TaskParse("Meet at 5pm").withPlace("office"))
        assertEquals("5:00 PM", TaskParse("Meet at 5pm at office").toTask(sid(0)).time)
        assertEquals("Office", TaskParse("Meet at 5pm at office").locVal)
    }

    @Test fun aPickedDayIsWrittenAsAWordTheParserReads() {
        val today = LocalDate.of(2026, 11, 5)
        assertEquals("today", dateWordFor(today, today))
        assertEquals("tomorrow", dateWordFor(today.plusDays(1), today))
        assertEquals("25/12", dateWordFor(LocalDate.of(2026, 12, 25), today))
        assertEquals(50, dayOffset("25/12", today))
        assertEquals("9:05", timeWordFor(java.time.LocalTime.of(9, 5)))
        assertEquals("21:00", timeWordFor(java.time.LocalTime.of(21, 0)))
    }

    @Test fun oneDayIsPickedThoughTomorrowIsAFriday() {
        val thursday = LocalDate.of(2026, 11, 5)
        val words = listOf("today", "tomorrow", "fri", "next week")
        assertEquals(2, dayChoice("friday", words, thursday))
        assertEquals(2, dayChoice("Fri", words, thursday))
        assertEquals(1, dayChoice("tomorrow", words, thursday))
        assertEquals(2, dayChoice("venerdì", words, thursday))
        assertEquals(2, dayChoice("venerdi", words, thursday))
        // written otherwise: the first that falls on that day
        assertEquals(1, dayChoice("6/11", words, thursday))
        assertEquals(1, dayChoice("domani", words, thursday))
        assertEquals(-1, dayChoice("sat", words, thursday))
        assertEquals(-1, dayChoice(null, words, thursday))
    }

    @Test fun aMentionIsTheFirstNameUnlessSomeoneElseHasIt() {
        val people = listOf("Anna Maria", "Luca", "Luca Bianchi")
        assertEquals("Anna", mentionOf("Anna Maria", people))
        assertEquals("LucaBianchi", mentionOf("Luca Bianchi", people))
        assertEquals("Luca", mentionOf("Luca", people))
        assertEquals("Marco", mentionOf("Marco", emptyList()))
        assertEquals("", mentionOf("!!", emptyList()))
        // whoever it is written for, the space finds them again
        val space = Space("Uni", people = people.map { Person(it) })
        people.forEach { assertEquals(it, personFor(space, "", mentionOf(it, people))) }
        assertNull(TaskParse("Call").who)
    }
}
