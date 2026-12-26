package me.pallino.logic.tasks

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import me.pallino.data.Reminder
import me.pallino.data.SpaceId
import me.pallino.data.settings.DayParts
import me.pallino.logic.TaskMark
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class AddContractTest {
    @Test fun androidReadsTheSameCasesAsPallinoWeb() {
        val json = checkNotNull(javaClass.getResourceAsStream("/add.json")).bufferedReader().use { it.readText() }
        val contract = Json.parseToJsonElement(json).jsonObject
        val context = contract.getValue("context").jsonObject
        val now = LocalDateTime.parse(context.getValue("localDateTime").jsonPrimitive.content)
        val space = SpaceId(context.getValue("space").jsonPrimitive.content)
        val places = context.getValue("places").jsonArray.map { it.jsonPrimitive.content }
        assertEquals("default", context.getValue("dayParts").jsonPrimitive.content)
        val cases = contract.getValue("cases").jsonArray
        check(cases.isNotEmpty())
        for (case in cases) {
            val text = case.jsonObject.getValue("text").jsonPrimitive.content
            val expected = case.jsonObject.getValue("expected").jsonObject
            fun field(key: String) = expected.getValue(key).jsonPrimitive.contentOrNull
            val task = TaskParse(text, places, now).toTask(space)
            assertEquals(text, field("title"), task.title)
            assertEquals(text, field("day"), task.day?.toString())
            assertEquals(text, field("deadline"), task.deadline?.toString())
            assertEquals(text, field("time"), task.time)
            assertEquals(text, field("location"), task.location)
            assertEquals(text, field("who"), task.who)
            assertEquals(text, expected.getValue("reminderCount").jsonPrimitive.int, task.reminders.size)
        }
    }

    @Test fun localTimeOffsetsAndUserPreferencesSurviveTheAdapter() {
        val now = LocalDateTime.of(2026, 12, 17, 10, 0)
        val text = "📞 Chiamare domani sera ;30m ;31/12/2028 alle 17 #docs"
        val read = TaskParse(text, now = now, dayParts = DayParts(evening = LocalTime.of(19, 30)))
        val task = read.toTask(SpaceId("test"))
        assertEquals("7:30 PM", task.time)
        assertEquals(now.toLocalDate().plusDays(1), task.day)
        assertEquals(listOf(Reminder.Before(30), Reminder.At(LocalDateTime.of(2028, 12, 31, 17, 0))), task.reminders)
        assertEquals("domani", text.substring(read.marks.single { it.first == TaskMark.Day }.second))
        assertEquals("#docs", text.substring(read.marks.single { it.first == TaskMark.Tag }.second))
        assertEquals(LocalDate.of(2028, 12, 31), TaskParse("Pagare 31/12/2028", now = now).toTask(SpaceId("test")).day)
    }

    @Test fun aWrittenDateIsReadAsTheTasksDayAndDeadline() {
        val today = LocalDate.of(2026, 12, 17)
        for (day in listOf(today.minusDays(2), today.plusDays(2), LocalDate.of(2028, 12, 31))) {
            val word = "${day.dayOfMonth}/${day.monthValue}/${day.year}"
            val read = TaskParse("Test $word by $word", now = today.atStartOfDay())
            val task = read.toTask(SpaceId("test"))
            assertEquals(day, task.day)
            assertEquals(day, task.deadline)
        }
    }

    @Test fun anOverflowingReminderRemainsText() {
        val read = TaskParse("Keep ;9999999999999999d")
        assertEquals("Keep ;9999999999999999d", read.toTask(SpaceId("test")).title)
        assertEquals(emptyList<Reminder>(), read.reminders)
    }
}
