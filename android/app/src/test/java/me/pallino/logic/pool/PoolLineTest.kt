package me.pallino.logic.pool

import me.pallino.data.SpaceId
import me.pallino.data.Task
import me.pallino.logic.TaskMark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

class PoolLineTest {
    /** A Wednesday. */
    private val now = LocalDateTime.of(2026, 12, 23, 9, 0)
    private fun line(text: String) = PoolLine(text, now)
    private fun task(text: String): Task = line(text).task(SpaceId("s"))

    @Test fun theHashIsTheProjectAndASecondOneStaysWritten() {
        val l = line("Book the table #dinner tomorrow at 8pm #friends !!")
        assertEquals("Book the table #friends", l.title)
        assertEquals("dinner", l.name)
        val t = l.task(SpaceId("s"))
        assertTrue(t.tags.isEmpty())
        assertEquals(LocalDate.of(2026, 12, 24), t.day)
        assertEquals("8:00 PM", t.time)
        assertEquals(2, t.prio)
    }

    @Test fun theOldSignForAProjectStillWorks() {
        assertEquals("thesis", line("Read &thesis").name)
        assertEquals("thesis" to "Read #exam", line("Read &thesis #exam").let { it.name to it.title })
    }

    @Test fun accentsAreLettersOfAName() {
        assertEquals("università" to "Iscrizione", line("Iscrizione #università").let { it.name to it.title })
        assertEquals("caffè-bar", line("Colazione #caffè-bar").name)
    }

    @Test fun onlyTheFirstHashIsOfferedNamesAsItIsTyped() {
        assertEquals("the", line("Read #the").typing)
        assertEquals(null, line("Read #thesis #ex").typing)
    }

    @Test fun aNumberSignAndAnAddressAreNotProjects() {
        assertEquals("Ticket #12", line("Ticket #12").title)
        assertEquals(null, line("Ticket #12").name)
        assertEquals(null, line("Read example.com/page#intro").name)
    }

    @Test fun aProjectAloneLeavesNoTitle() {
        assertEquals("", line("#thesis").title)
        assertEquals("", line("tomorrow").title)
        assertEquals("", line("  ").title)
    }

    @Test fun daysWrittenInWordsAreRead() {
        fun day(text: String) = task(text).day
        assertEquals(LocalDate.of(2027, 1, 5), day("Dentista 5 gennaio"))
        assertEquals(LocalDate.of(2027, 1, 5), day("Dentist on January 5th"))
        assertEquals(LocalDate.of(2027, 1, 5), day("Dentist 5 Jan"))
        assertEquals(LocalDate.of(2028, 3, 3), day("Visita il 3 marzo 2028"))
        assertEquals(LocalDate.of(2027, 5, 1), day("Festa 1° maggio"))
        assertNull(day("Buy 3 set of cards"))
        assertNull(day("Pay 31 february"))
        assertEquals("Dentista", task("Dentista il 5 gennaio alle 10").title)
        assertEquals("10:00 AM", task("Dentista il 5 gennaio alle 10").time)
        assertEquals(LocalDate.of(2027, 1, 15), task("Report entro il 15 gennaio").deadline)
        assertNull(task("Report entro il 15 gennaio").day)
    }

    @Test fun anHourWithoutMinutesIsRead() {
        assertEquals("6:00 PM", task("Call Anna today at 18").time)
        assertEquals("8:00 AM", task("Run at 8 with Luca").time)
        assertEquals("5:00 PM", task("Tea at 5").time)
        assertEquals("", task("Look at 3 houses").time)
        assertEquals("Look at 3 houses", task("Look at 3 houses").title)
    }

    @Test fun theMarksAreWhereTheWordsAre() {
        val text = "Dentista il 5 gennaio #salute alle 10"
        val marks = line(text).marks.associate { (m, r) -> m to text.substring(r) }
        assertEquals("il 5 gennaio", marks[TaskMark.Day])
        assertEquals("#salute", marks[TaskMark.Tag])
        assertEquals("alle 10", marks[TaskMark.Time])
        assertEquals(text.length, plainWords(text).first.length)
    }

    @Test fun editingKeepsTheRestAsItWasWritten() {
        val l = line("Dentista 5 gennaio #salute")
        assertEquals("Dentista 5 gennaio #salute !!", l.withPriority(2))
        assertEquals("Dentista #salute tomorrow", l.withDay("tomorrow"))
        assertEquals("Dentista #salute", l.withDay(null))
        assertEquals("Buy bread #groceries", line("Buy bread #gro").withName("groceries"))
        assertEquals("Buy bread #groceries", line("Buy bread").withName("groceries"))
    }

    @Test fun whatIsBeingTypedIsKnown() {
        assertEquals("gro", line("Bread #gro").typing)
        assertEquals("", line("Bread #").typing)
        assertNull(line("Bread #gro ").typing)
        assertEquals("lu", line("Dinner @lu").typingPerson)
    }

    @Test fun aTaskBecomesALineThatReadsTheSame() {
        val t = task("Book the table saturday 20:00 ~1h30 !! #dinner by 5 jan").copy(who = "Luca")
        val l = lineOf(t, "Dinner", "Luca", now.toLocalDate())
        assertEquals("Book the table saturday 20:00 ~1h30 !! #Dinner @Luca by 5 Jan", l)
        val again = task(l)
        assertEquals(t.copy(who = "Luca"), again)
        assertEquals(Duration.ofMinutes(90), again.duration)
    }

    @Test fun aDayGoneIsWrittenWithItsYear() {
        val gone = LocalDate.of(2026, 12, 20)
        assertEquals("20 Dec 2026", plainDayWord(gone, now.toLocalDate()))
        assertEquals(gone, task("Call " + plainDayWord(gone, now.toLocalDate())).day)
    }

    @Test fun onlyWhatChangedInTheLineChangesInTheTask() {
        // a title with a word that reads as a day, and a place the line doesn't say
        val t = Task(me.pallino.data.TaskId("t"), SpaceId("s"), "Read today news", desc = "All of it", location = "Bar", tags = listOf("x"))
        val before = line(lineOf(t, null, null, now.toLocalDate()))
        assertEquals(t, t.changed(before, before))
        val after = t.changed(before, line(before.withPriority(1)))
        assertEquals(t.copy(prio = 1), after)
        assertFalse(after.desc.isEmpty())
    }

    @Test fun theWordsOfANoteAreAllButItsProject() {
        fun words(text: String) = PoolLine(text, LocalDateTime.of(2026, 12, 23, 9, 0)).words
        assertEquals("Ask about the cover tomorrow at 18", words("Ask about the cover #thesis tomorrow at 18"))
        assertEquals("Call Anna !!", words("Call Anna !! &thesis"))
        assertEquals("", words("#thesis"))
        assertEquals("Room #12, then #two", words("Room #12, #one then #two"))
    }
}
