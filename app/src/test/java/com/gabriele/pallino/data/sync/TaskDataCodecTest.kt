package com.gabriele.pallino.data.sync

import com.gabriele.pallino.data.HabitProgress
import com.gabriele.pallino.data.Recurrence
import com.gabriele.pallino.data.Reminder
import com.gabriele.pallino.data.RepeatUnit
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.TaskId
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

/** A task's `data` as pallino-cloud's DATA.md has it. */
class TaskDataCodecTest {
    private val envelope = Task(TaskId("t1"), SpaceId("s1"), "")

    private val full = envelope.copy(
        title = "Scrivere il capitolo 2", desc = "Con le fonti", day = LocalDate.of(2026, 11, 17), time = "5:00 PM",
        deadline = LocalDate.of(2026, 11, 20), deadlineTime = "9:00 AM", prio = 2, duration = Duration.ofMinutes(90),
        tags = listOf("tesi"), who = "Anna", location = "Library", done = true, started = true,
        reminders = listOf(Reminder.Before(30), Reminder.At(LocalDateTime.of(2026, 11, 17, 9, 0))),
        recurrence = Recurrence(RepeatUnit.Week, 2, fromCompletion = true, anchorDay = 17),
        habit = HabitProgress(5, 2, 3, LocalDate.of(2026, 11, 10), LocalDate.of(2026, 11, 10)), source = "devo scrivere",
    )

    @Test fun everyFieldGoesAndComesBack() {
        val data = TaskDataCodec.write(full, "Anna", null)
        assertEquals(full, TaskDataCodec.read(data, envelope))
        // the backup's names, with dates as ISO days
        assertEquals(JsonPrimitive("2026-11-17"), data["due"])
        assertEquals(JsonPrimitive(90L), data["durationMinutes"])
        assertEquals(JsonPrimitive(1), data["schema"])
        assertEquals(JsonNull, TaskDataCodec.write(envelope.copy(title = "x"), "", null)["due"])
    }

    @Test fun whatAnotherAppWroteGoesBackAsItCame() {
        val raw = Json.parseToJsonElement("""{"schema":1,"title":"Old","colour":"teal","who":"x"}""") as JsonObject
        val written = TaskDataCodec.write(full, "6f0c0000-0000-4000-8000-000000000009", raw)
        assertEquals(JsonPrimitive("teal"), written["colour"])
        assertEquals("6f0c0000-0000-4000-8000-000000000009", TaskDataCodec.who(written))
        assertEquals("Scrivere il capitolo 2", TaskDataCodec.read(written, envelope).title)
    }

    @Test fun whatIsMissingOrUnknownIsItsDefault() {
        val odd = Json.parseToJsonElement(
            """{"title":"Odd","prio":9,"due":"tomorrow","durationMinutes":100000,"done":"yes","recurrence":{"unit":"Fortnight"},"habit":7,"reminders":["soon","before 15"]}""",
        ) as JsonObject
        val read = TaskDataCodec.read(odd, envelope)
        assertEquals(envelope.copy(title = "Odd", reminders = listOf(Reminder.Before(15))), read)
    }
}
