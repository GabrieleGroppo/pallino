package me.pallino.data.ai

import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TaskExtractionProtocolTest {
    private val request = TaskExtractionRequest(
        "Piano\nDomani alle 15 Marco deve portare la bici in via Roma #bici, urgente! Ricordamelo 30 minuti prima. Ogni lunedì palestra.",
        LocalDate.of(2026, 1, 4).atTime(9, 30), ZoneId.of("Europe/Rome"), people = listOf("Marco Bianchi"),
    )

    /** A task with [fields] in place of what a task that says nothing more has. */
    private fun task(vararg fields: Pair<String, String>, evidence: String = "Domani alle 15 Marco deve portare la bici in via Roma #bici, urgente!"): String {
        val values = linkedMapOf(
            "title" to "\"Portare la bici\"", "evidence" to "\"$evidence\"", "description" to "null", "day" to "null", "time" to "null",
            "deadline" to "null", "deadlineTime" to "null", "priority" to "null", "tags" to "[]", "assignee" to "null",
            "location" to "null", "reminders" to "[]", "recurrence" to "null", "parent" to "null",
        )
        fields.forEach { (k, v) -> values[k] = v }
        return values.entries.joinToString(",", "{", "}") { (k, v) -> "\"$k\":$v" }
    }

    private fun response(vararg tasks: String) = """{"version":2,"tasks":[${tasks.joinToString(",")}]}"""

    private fun full(vararg fields: Pair<String, String>) = response(task(*fields))

    @Test fun validatesItalianAndEnglishEvidenceDatesAndHierarchy() {
        val both = request.copy(text = "Devo chiamare Luca domani. I will send the report tomorrow.")
        val proposals = TaskExtractionProtocol.parse(response(
            task("day" to "\"2026-11-03\"", evidence = "Devo chiamare Luca domani"), task("parent" to "0", evidence = "I will send the report tomorrow"),
        ), both)
        assertEquals(LocalDate.of(2026, 11, 3), proposals[0].day)
        assertEquals(0, proposals[1].parent)
        assertEquals("I will send the report tomorrow", proposals[1].evidence)
    }

    @Test fun rejectsInvalidStructureDatesEvidenceAndHierarchy() {
        val invalid = listOf(
            full("day" to "\"2026-02-30\""), full("day" to "\"tomorrow\""), full("parent" to "0"), full("parent" to "-1"), full("parent" to "0.5"),
            full("title" to "\"\""), full("title" to "42"), full("evidence" to "\"\""), response(task(evidence = "Invented quote")),
            full().replace("\"deadline\":null,", ""), full().replace("\"version\":2", "\"version\":1"),
            full() + " trailing", "```json\n${full()}\n```",
            response(task(), task("parent" to "0"), task("parent" to "1")),
        )
        invalid.forEach { raw -> assertTrue(raw, runCatching { TaskExtractionProtocol.parse(raw, request) }.isFailure) }
        assertTrue(TaskExtractionProtocol.parse(response(), request).isEmpty())
    }

    @Test fun theProtocolReadsEveryFieldOfATask() {
        val task = TaskExtractionProtocol.parse(full(
            "day" to "\"2026-01-05\"", "time" to "\"15:00\"", "priority" to "1", "tags" to "[\"bici\"]", "assignee" to "\"Marco Bianchi\"",
            "location" to "\"via Roma\"", "description" to "\"Con la ruota davanti\"",
            "reminders" to """[{"minutesBefore":30,"at":null},{"minutesBefore":null,"at":"2026-01-05T09:00"}]""",
            "recurrence" to """{"unit":"week","interval":1,"fromCompletion":false}""",
        ), request).single()
        assertEquals(LocalDate.of(2026, 1, 5), task.day)
        assertEquals(java.time.LocalTime.of(15, 0), task.time)
        assertEquals(1, task.priority)
        assertEquals(listOf("bici"), task.tags)
        assertEquals("Marco Bianchi", task.assignee)
        assertEquals("via Roma", task.location)
        assertEquals("Con la ruota davanti", task.description)
        assertEquals(listOf(me.pallino.data.Reminder.Before(30), me.pallino.data.Reminder.At(java.time.LocalDateTime.of(2026, 1, 5, 9, 0))), task.reminders)
        assertEquals(me.pallino.data.Recurrence(me.pallino.data.RepeatUnit.Week), task.recurrence)
    }

    @Test fun whatTheNoteDoesNotSayIsLeftOutNotSaved() {
        val task = TaskExtractionProtocol.parse(full(
            // nobody called Giulia, no #lavoro, no office in the note: made up
            "assignee" to "\"Giulia\"", "tags" to "[\"lavoro\",\"#bici\"]", "location" to "\"Milano\"",
            "deadlineTime" to "\"17:00\"",
        ), request).single()
        assertNull(task.assignee)
        assertEquals(listOf("bici"), task.tags)
        assertNull(task.location)
        // a deadline time without a deadline
        assertNull(task.deadlineTime)
        assertEquals("Marco Bianchi", TaskExtractionProtocol.parse(full("assignee" to "\"Marco Bianchi\""), request).single().assignee)
    }

    @Test fun theProtocolRejectsMalformedFields() {
        val invalid = listOf(
            full("time" to "\"25:00\""), full("time" to "\"3pm\""), full("priority" to "4"), full("priority" to "0"),
            full("tags" to "[\"a\",\"b\",\"c\",\"d\"]"), full("tags" to "[1]"),
            full("reminders" to """[{"minutesBefore":30,"at":"2026-01-05T09:00"}]"""),
            full("reminders" to """[{"minutesBefore":null,"at":null}]"""),
            full("reminders" to """[{"minutesBefore":-5,"at":null}]"""),
            full("reminders" to """[{"minutesBefore":null,"at":"tomorrow"}]"""),
            full("recurrence" to """{"unit":"weekday","interval":2,"fromCompletion":false}"""),
            full("recurrence" to """{"unit":"fortnight","interval":1,"fromCompletion":false}"""),
            full("recurrence" to """{"unit":"week","interval":1}"""),
            full("description" to "\"Portare la bici\""),
            full().replace(",\"location\":null", ""),
        )
        invalid.forEach { raw -> assertTrue(raw, runCatching { TaskExtractionProtocol.parse(raw, request) }.isFailure) }
    }

    @Test fun thePromptListsEveryFieldAndTheNoteComesLastAsData() {
        val keys = org.json.JSONObject(full()).getJSONArray("tasks").getJSONObject(0).keys().asSequence().toList()
        keys.forEach { assertTrue(it, TaskExtractionProtocol.SYSTEM.contains("\n$it: ")) }
        val input = TaskExtractionProtocol.input(request)
        assertTrue(input.contains("currentDate: 2026-01-04 (Sunday)"))
        assertTrue(input.contains("currentTime: 09:30"))
        assertTrue(input.contains("people: Marco Bianchi"))
        assertTrue(input.contains("evening: 21:00"))
        assertTrue(input.endsWith(request.text))
        assertFalse(TaskExtractionProtocol.SYSTEM.contains("Marco deve portare"))
    }
}
