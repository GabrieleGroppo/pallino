package com.gabriele.pallino.logic

import com.gabriele.pallino.data.sid
import com.gabriele.pallino.data.inDays
import com.gabriele.pallino.data.Recurrence
import com.gabriele.pallino.data.RepeatUnit
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class RecurrenceTest {
    private val monday = LocalDate.of(2026, 10, 26)

    @Test fun fixedCadenceSkipsMissedDatesButCompletionCadenceStartsFromToday() {
        val scheduled = monday
        val completed = monday.plusDays(8)
        assertEquals(monday.plusDays(9), Recurrence(RepeatUnit.Day, 3).next(scheduled, completed))
        assertEquals(monday.plusDays(11), Recurrence(RepeatUnit.Day, 3, true).next(scheduled, completed))
        // Finishing early still advances a fixed schedule from its planned date.
        assertEquals(monday.plusWeeks(2), Recurrence(RepeatUnit.Week).next(monday.plusWeeks(1), monday))
    }

    @Test fun monthEndsAndLeapYearsDoNotDrift() {
        val monthly = Recurrence(RepeatUnit.Month, anchorDay = 31)
        val jan = LocalDate.of(2027, 1, 31)
        val feb = monthly.next(jan, jan)
        assertEquals(LocalDate.of(2027, 2, 28), feb)
        assertEquals(LocalDate.of(2027, 3, 31), monthly.next(feb, feb))
        val yearly = Recurrence(RepeatUnit.Year, anchorDay = 29)
        val leap = LocalDate.of(2024, 2, 29)
        assertEquals(LocalDate.of(2028, 2, 29), yearly.next(leap, LocalDate.of(2027, 3, 1)))
        val twoMonths = Recurrence(RepeatUnit.Month, 2, anchorDay = 31)
        assertEquals(LocalDate.of(2027, 11, 30), twoMonths.next(jan, LocalDate.of(2027, 10, 31)))
    }

    @Test fun weekdaysSkipTheWeekend() {
        val rule = Recurrence(RepeatUnit.Weekday)
        val friday = monday.plusDays(4)
        assertEquals(monday.plusWeeks(1), rule.next(friday, friday))
        assertEquals(monday.plusWeeks(1), rule.first(friday.plusDays(1)))
    }

    @Test fun italianAndEnglishRepeatPhrasesAreRemovedFromTheTitle() {
        val cases = mapOf(
            "Read every day" to Recurrence(), "Leggere ogni giorno" to Recurrence(),
            "Leggere tutti i giorni" to Recurrence(), "Read daily" to Recurrence(),
            "Call every 2 weeks" to Recurrence(RepeatUnit.Week, 2),
            "Chiamare ogni 2 settimane" to Recurrence(RepeatUnit.Week, 2),
            "Clean every! 3 months" to Recurrence(RepeatUnit.Month, 3, true),
            "Pulire ogni! 3 mesi" to Recurrence(RepeatUnit.Month, 3, true),
            "Work every weekday" to Recurrence(RepeatUnit.Weekday),
            "Lavorare ogni giorno lavorativo" to Recurrence(RepeatUnit.Weekday),
            "Lavorare ogni giorno feriale" to Recurrence(RepeatUnit.Weekday),
            "Renew yearly" to Recurrence(RepeatUnit.Year),
        )
        cases.forEach { (text, expected) ->
            val parsed = TaskParse(text, now = monday.atTime(10, 0))
            assertEquals(text, expected, parsed.toTask(sid(0)).recurrence)
            assertTrue(text, parsed.chips.any { it == expected.label })
            assertNotNull(parsed.toTask(sid(0)).day)
            assertEquals(text.substringBefore(" every").substringBefore(" ogni").substringBefore(" tutti").substringBefore(" daily").substringBefore(" yearly"), parsed.toTask(sid(0)).title)
        }
        val task = TaskParse("Leggere ogni giorno starting domani alle 17 entro venerdì ;1h #book !!", now = monday.atTime(10, 0)).toTask(sid(0))
        assertEquals("Leggere", task.title)
        assertEquals(monday.plusDays(1), task.day)
        assertEquals("5:00 PM", task.time)
        assertEquals(monday.plusDays(4), task.deadline)
        assertEquals(2, task.prio)
        assertEquals(listOf("book"), task.tags)
    }

    @Test fun namedWeekdaysAndAnExplicitStartDateWork() {
        val now = monday.atTime(10, 0)
        for (text in listOf("Call every Friday", "Call ogni venerdì")) {
            val task = TaskParse(text, now = now).toTask(sid(0))
            assertEquals("Call", task.title)
            assertEquals(monday.plusDays(4), task.day)
            assertEquals(RepeatUnit.Week, task.recurrence!!.unit)
        }
        assertEquals(monday.plusDays(1), TaskParse("Read every week starting tomorrow", now = now).toTask(sid(0)).day)
        assertEquals(monday.plusDays(7), TaskParse("Read every week starting next week", now = now).toTask(sid(0)).day)
        assertEquals(monday.plusDays(7), TaskParse("Work every weekday", now = monday.plusDays(5).atTime(10, 0)).toTask(sid(0)).day)
    }

    @Test fun invalidIntervalsAndUnrelatedWordsStayInTheTitle() {
        for (text in listOf("Read every 0 days", "Read every 1000 days", "Read everydayness", "Call someone")) {
            assertNull(text, TaskParse(text).toTask(sid(0)).recurrence)
        }
    }
}
