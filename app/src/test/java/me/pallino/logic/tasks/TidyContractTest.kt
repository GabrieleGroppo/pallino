package me.pallino.logic.tasks

import kotlinx.serialization.json.*
import me.pallino.data.ProjectId
import me.pallino.data.SpaceId
import me.pallino.data.ai.TaskTidyProtocol
import me.pallino.data.ai.TaskTidyRequest
import me.pallino.data.ai.TidySpace
import me.pallino.logic.tidy.tidyDay
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDateTime
import java.time.ZoneId

/** Replay the web fixtures through the real response validator, without an AI provider. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TidyContractTest {
    @Test fun recordedAnswersAndAddPreviews() {
        val text = checkNotNull(javaClass.getResourceAsStream("/tidy.json")).bufferedReader().use { it.readText() }
        val contract = Json.parseToJsonElement(text).jsonObject
        fun JsonObject.string(key: String) = getValue(key).jsonPrimitive.content
        fun JsonObject.strings(key: String) = getValue(key).jsonArray.map { it.jsonPrimitive.content }
        val now = LocalDateTime.parse(contract.string("now"))
        val places = contract.strings("places")
        val spaces = contract.getValue("spaces").jsonArray.map {
            TidySpace(it.jsonObject.string("name"), projects = it.jsonObject.strings("projects"))
        }
        val cases = contract.getValue("cases").jsonArray
        check(cases.isNotEmpty())
        for (item in cases) {
            val c = item.jsonObject
            val name = c.string("name")
            val written = c.string("written")
            val parse = TaskParse(written, places, now)
            val task = parse.toTask(SpaceId("Personal"))
            val rules = Tidied.readingOf(task).copy(space = task.space.value, project = parse.projectToken)
            val request = TaskTidyRequest(written, rules, now, ZoneId.of("Europe/Rome"), places, spaces = spaces)
            val raw = c.getValue("answer").toString()
            if (c.getValue("preview") == JsonNull) {
                val error = assertThrows(name, RuntimeException::class.java) { TaskTidyProtocol.parse(raw, request) }
                assertTrue(name, error is IllegalArgumentException || error is java.time.format.DateTimeParseException)
                continue
            }
            val answer = TaskTidyProtocol.parse(raw, request)
            val day = tidyDay(answer.day?.epochDay(), answer.time?.minutesOfDay(), task.day?.takeIf { task.recurrence != null }?.epochDay(),
                now.toLocalDate().epochDay())
            val ai = answer.copy(day = day?.asDate())
            val done = Tidied(written, rules, ai, ai.space?.let(::SpaceId), ai.project?.let(::ProjectId))
            assertEquals(name, c.strings("fields"), done.disagreements.map { it.name })
            val preview = done.textOnAdd(places, now)
            assertEquals(name, c.string("preview"), preview)
            if (done.disagreements.isNotEmpty()) assertSame(name, task, done.applyTo(task, false))
            val saved = done.applyTo(task, true)
            assertEquals(name, ai.title, saved.title)
            assertEquals(name, ai.day, saved.day)
            assertEquals(name, ai.deadline, saved.deadline)
            if (done.changes(true)) assertEquals(name, written, saved.source)
            val reread = TaskParse(preview, places, now).toTask(task.space)
            assertEquals(name, Tidied.readingOf(saved), Tidied.readingOf(reread))
            assertEquals(name, task.reminders, reread.reminders)
            assertEquals(name, task.tags, reread.tags)
            assertEquals(name, task.who, reread.who)
            assertEquals(name, task.duration, reread.duration)
            assertEquals(name, task.recurrence, reread.recurrence)
        }
    }
}
