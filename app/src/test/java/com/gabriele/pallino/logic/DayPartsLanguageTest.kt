package com.gabriele.pallino.logic

import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.RepeatUnit
import com.gabriele.pallino.data.sid
import com.gabriele.pallino.data.settings.DayParts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.LocalTime

/** "Tomorrow morning", "domani sera": the time of the part of the day, unless one is written. */
class DayPartsLanguageTest {
    // a Wednesday at 10:30
    private val now = LocalDateTime.of(2026, 10, 28, 10, 30)
    private val today = now.toLocalDate()
    private fun task(text: String, parts: DayParts = DayParts()) = TaskParse(text, now = now, dayParts = parts).toTask(sid(0))

    @Test fun aPartOfTheDayAfterTheDayGivesItsTimeInEnglishAndItalian() {
        listOf(
            "Call Bob tomorrow morning" to "10:00 AM", "Call Bob tomorrow afternoon" to "4:00 PM", "Call Bob tomorrow evening" to "9:00 PM",
            "Chiamare Bob domani mattina" to "10:00 AM", "Chiamare Bob domani pomeriggio" to "4:00 PM", "Chiamare Bob domani sera" to "9:00 PM",
        ).forEach { (text, time) ->
            val t = task(text)
            assertEquals(text, today.plusDays(1), t.day)
            assertEquals(text, time, t.time)
            // the part of the day doesn't stay in the title
            assertEquals(text, text.substringBefore(" tomorrow").substringBefore(" domani"), t.title)
        }
        // another day, and a date
        assertEquals(today.plusDays(2) to "9:00 PM", task("Cena venerdì sera").let { it.day to it.time })
        assertEquals(today.plusDays(9) to "10:00 AM", task("Dentist 6/11 morning").let { it.day to it.time })
        assertEquals("Tomorrow · 10:00", TaskParse("Call Bob tomorrow morning", now = now).dateVal)
    }

    @Test fun theTimesAreTheOnesSetInProfile() {
        val parts = DayParts(LocalTime.of(8, 15), LocalTime.of(14, 0), LocalTime.of(19, 30))
        assertEquals("8:15 AM", task("Run tomorrow morning", parts).time)
        assertEquals("2:00 PM", task("Studiare domani pomeriggio", parts).time)
        assertEquals("7:30 PM", task("Cena domani sera", parts).time)
    }

    @Test fun aTimeWrittenWinsAndThePartSaysWhichHalfOfTheDay() {
        assertEquals("9:00 AM", task("Chiamare domani mattina alle 9").time)
        // "alle 5" alone is 17:00, in the morning it's 5:00
        assertEquals("5:00 AM", task("Partire domani mattina alle 5").time)
        assertEquals("8:00 PM", task("Cena domani sera alle 8").time)
        assertEquals("8:30 PM", task("Dinner tomorrow evening 8:30").time)
        assertEquals("7:00 AM", task("Run tomorrow morning at 7am").time)
        assertEquals("3:00 PM", task("Call tomorrow afternoon at 3pm").time)
        assertEquals("Cena", task("Cena domani sera alle 8").title)
    }

    @Test fun todaysPartsOfTheDay() {
        listOf(
            "Call Bob this morning" to "10:00 AM", "Call Bob this afternoon" to "4:00 PM", "Call Bob this evening" to "9:00 PM",
            "Call Bob tonight" to "9:00 PM", "Chiamare Bob stamattina" to "10:00 AM", "Chiamare Bob stamani" to "10:00 AM",
            "Chiamare Bob questo pomeriggio" to "4:00 PM", "Chiamare Bob questa sera" to "9:00 PM", "Chiamare Bob stasera" to "9:00 PM",
            "Chiamare Bob oggi pomeriggio" to "4:00 PM",
        ).forEach { (text, time) ->
            val t = task(text)
            assertEquals(text, today, t.day)
            assertEquals(text, time, t.time)
            assertEquals(text, if (text.startsWith("Call")) "Call Bob" else "Chiamare Bob", t.title)
        }
    }

    @Test fun aDeadlineAndARepeatTakeThePartToo() {
        val d = task("Consegnare la relazione entro domani sera")
        assertEquals(today.plusDays(1), d.deadline)
        assertEquals("9:00 PM", d.deadlineTime)
        assertEquals("Consegnare la relazione", d.title)
        assertNull(d.day)
        assertEquals("9:00 PM", task("Send the report by friday evening").deadlineTime)
        assertEquals("7:00 PM", task("Send the report by friday evening 7:00").deadlineTime)
        assertEquals("10:00 AM", task("Pagare entro venerdì mattina").deadlineTime)
        val r = task("Palestra ogni lunedì sera")
        assertEquals(RepeatUnit.Week, r.recurrence?.unit)
        assertEquals(today.plusDays(5), r.day) // next Monday
        assertEquals("9:00 PM", r.time)
        assertEquals("Palestra", r.title)
    }

    @Test fun tasksTakenFromANoteToo() {
        val note = Note(NoteId("n"), sid(0), "Plan", "- Chiamare Luca domani sera\n- Buy bread")
        val proposed = extractTasks(note, emptyList(), dayParts = DayParts(evening = LocalTime.of(19, 0))).map { it.task }
        // in a note (not a list) only a line with a day, a priority or a deadline is a task
        assertEquals(listOf("Chiamare Luca" to "7:00 PM"), proposed.map { it.title to it.time })
    }

    @Test fun aPartOfTheDayAloneIsJustAWord() {
        val p = TaskParse("Leggere un libro la sera", now = now)
        assertFalse(p.dateSet)
        assertEquals("Leggere un libro la sera", p.toTask(sid(0)).title)
        assertEquals("", task("Morning pages").time)
        // a reminder keeps its own times
        assertEquals("", task("Call Bob ;tomorrow morning").time)
    }

    @Test fun theDateAndTimeHelpersKeepThePartOfTheDayInStep() {
        val p = TaskParse("Call Bob tomorrow morning", now = now)
        assertEquals("Call Bob friday morning", p.withDate("friday"))
        assertEquals("Call Bob tomorrow at 9am", p.withTime("9am"))
        assertEquals("Call Bob", p.withoutDate())
        assertEquals("Call Bob tomorrow morning", TaskParse("Call Bob this morning", now = now).withDate("tomorrow"))
    }
}
