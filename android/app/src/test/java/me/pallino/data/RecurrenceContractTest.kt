package me.pallino.data

import kotlinx.serialization.json.*
import me.pallino.logic.tasks.asDate
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import kotlin.random.Random

class RecurrenceContractTest {
    @Test fun sameSavedDatesAndHistoryAsTheWeb() {
        val text = checkNotNull(javaClass.getResourceAsStream("/recurrence.json")).bufferedReader().use { it.readText() }
        val cases = Json.parseToJsonElement(text).jsonObject.getValue("cases").jsonArray
        check(cases.isNotEmpty())
        for (row in cases) {
            val c = row.jsonObject
            fun field(key: String) = c.getValue(key).jsonPrimitive.content
            val rule = Recurrence(RepeatUnit.valueOf(field("unit")), c["interval"]?.jsonPrimitive?.int ?: 1,
                c["fromCompletion"]?.jsonPrimitive?.boolean ?: false, c["anchorDay"]?.jsonPrimitive?.int)
            val day = LocalDate.parse(field("scheduled"))
            val today = LocalDate.parse(field("today"))
            val previous = c["previous"]?.jsonObject?.let {
                HabitProgress(it.getValue("total").jsonPrimitive.int, it.getValue("streak").jsonPrimitive.int,
                    it.getValue("best").jsonPrimitive.int, LocalDate.parse(it.getValue("lastCompleted").jsonPrimitive.content),
                    LocalDate.parse(it.getValue("lastScheduled").jsonPrimitive.content))
            } ?: HabitProgress()
            val expected = c["expected"]?.jsonObject
            val plan = rule.complete(day, today, previous)
            assertEquals(field("name"), field("next"), rule.next(day, today).toString())
            assertEquals(field("name"), field("next"), plan.day.asDate().toString())
            assertEquals(field("name"), rule.anchorDay ?: day.dayOfMonth, plan.anchorDay)
            assertEquals(field("name"), HabitProgress(expected?.get("total")?.jsonPrimitive?.int ?: 1,
                expected?.get("streak")?.jsonPrimitive?.int ?: 1, expected?.get("best")?.jsonPrimitive?.int ?: 1,
                today, day), plan.habit.asHabit())
        }
    }

    /** Independent reference: walk one period at a time instead of jumping to the completion month. */
    @Test fun compareFiftyThousandSchedulesToJavaTime() {
        val random = Random(271828)
        repeat(50_000) {
            val start = LocalDate.of(1800, 1, 1).plusDays(random.nextLong(146_097))
            val today = start.plusDays(random.nextLong(-730, 1_461))
            val unit = RepeatUnit.entries.random(random)
            val every = if (unit == RepeatUnit.Weekday) 1 else listOf(1, 2, 3, 7, 12, 31, 999).random(random)
            val rule = Recurrence(unit, every, random.nextBoolean(), listOf(null, 1, 28, 29, 30, 31).random(random))
            val base = if (rule.fromCompletion) today else start
            val anchor = if (rule.fromCompletion) today.dayOfMonth else rule.anchorDay ?: start.dayOfMonth
            var next = if (unit == RepeatUnit.Weekday) maxOf(start, today) else base
            do {
                next = when (unit) {
                    RepeatUnit.Weekday -> next.plusDays(1)
                    RepeatUnit.Day -> next.plusDays(every.toLong())
                    RepeatUnit.Week -> next.plusWeeks(every.toLong())
                    RepeatUnit.Month, RepeatUnit.Year -> {
                        val target = YearMonth.from(next).plusMonths(every * if (unit == RepeatUnit.Year) 12L else 1L)
                        target.atDay(minOf(anchor, target.lengthOfMonth()))
                    }
                }
            } while (next <= today || unit == RepeatUnit.Weekday && next.dayOfWeek.value > 5)
            val actual = rule.next(start, today)
            if (next != actual) assertEquals("case $it, $rule, $start completed $today", next, actual)
        }
    }
}
