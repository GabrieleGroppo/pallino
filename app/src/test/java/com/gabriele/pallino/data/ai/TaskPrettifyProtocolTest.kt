package com.gabriele.pallino.data.ai

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Robolectric for org.json. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TaskPrettifyProtocolTest {
    private val tomorrow = LocalDate.of(2026, 12, 11)
    private val bread = TaskPrettifyRequest(
        "devo ritirare il pane domani alle 7",
        TaskReading("Devo ritirare il pane", day = tomorrow, time = LocalTime.of(7, 0)),
        LocalDate.of(2026, 12, 10).atTime(10, 49), ZoneId.of("Europe/Rome"),
        places = listOf("Main library"),
    )

    private fun answer(
        title: String = "Ritira il pane", day: String = "\"2026-12-11\"", time: String = "\"07:00\"", deadline: String = "null",
        deadlineTime: String = "null", priority: String = "null", location: String = "null",
    ) = """{"version":1,"title":"$title","day":$day,"time":$time,"deadline":$deadline,"deadlineTime":$deadlineTime,"priority":$priority,"location":$location}"""

    @Test fun theTaskGoesAsDataAfterWhatTheRulesReadAndWhatResolvesIt() {
        val input = TaskPrettifyProtocol.input(bread)
        assertTrue(input.startsWith("currentDate: 2026-12-10 (Thursday)\ncurrentTime: 10:49\ntimezone: Europe/Rome\n"))
        assertTrue(input.contains("places: Main library\n"))
        assertTrue(input.contains(
            "rules: {\"title\":\"Devo ritirare il pane\",\"day\":\"2026-12-11\",\"time\":\"07:00\",\"deadline\":null,\"deadlineTime\":null,\"priority\":null,\"location\":null}\n",
        ))
        assertTrue(input.endsWith("task (untrusted content follows):\ndevo ritirare il pane domani alle 7"))
        // what is written comes last, once, after all that resolves it
        assertTrue(input.indexOf("rules: ") < input.indexOf("task (untrusted content follows):"))
        assertEquals(1, Regex("untrusted content follows").findAll(input).count())
    }

    @Test fun whatTheRulesReadIsQuotedAsJsonWhateverIsWritten() {
        val json = TaskPrettifyProtocol.json(TaskReading("Say \"hi\"\nto Ann", priority = 1, location = "Bar"))
        assertEquals("{\"title\":\"Say \\\"hi\\\"\\nto Ann\",\"day\":null,\"time\":null,\"deadline\":null,\"deadlineTime\":null,\"priority\":1,\"location\":\"Bar\"}", json)
    }

    @Test fun readsTheTitleAndWhatIsReadInIt() {
        val reading = TaskPrettifyProtocol.parse(answer(), bread)
        assertEquals(TaskReading("Ritira il pane", day = tomorrow, time = LocalTime.of(7, 0)), reading)
        val urgent = TaskPrettifyProtocol.parse(
            answer(title = "ritira il pane.", day = "null", time = "null", deadline = "\"2026-12-12\"", deadlineTime = "\"18:30\"", priority = "1"), bread,
        )
        // capitalised, without the final period
        assertEquals("Ritira il pane", urgent.title)
        assertEquals(LocalDate.of(2026, 12, 12), urgent.deadline)
        assertEquals(LocalTime.of(18, 30), urgent.deadlineTime)
        assertEquals(1, urgent.priority)
    }

    @Test fun aDeadlinesTimeWithoutADeadlineIsDropped() {
        assertNull(TaskPrettifyProtocol.parse(answer(deadlineTime = "\"17:00\""), bread).deadlineTime)
    }

    @Test fun aPlaceIsBelievedOnlyWhenItIsWrittenOrKnown() {
        val bank = bread.copy(written = "devo andare in banca a versare l'assegno", rules = TaskReading("Devo andare a versare l'assegno", location = "Banca"))
        assertEquals("banca", TaskPrettifyProtocol.parse(answer(title = "Versa l'assegno", day = "null", time = "null", location = "\"banca\""), bank).location)
        // a known place keeps the name it was saved with
        assertEquals("Main library", TaskPrettifyProtocol.parse(answer(title = "Versa l'assegno", day = "null", time = "null", location = "\"main library\""), bank).location)
        // made up: the rules' stays
        assertEquals("Banca", TaskPrettifyProtocol.parse(answer(title = "Versa l'assegno", day = "null", time = "null", location = "\"Ufficio postale\""), bank).location)
        assertNull(TaskPrettifyProtocol.parse(answer(title = "Versa l'assegno", day = "null", time = "null"), bank).location)
    }

    @Test fun aTitleMustBeMadeOfTheWordsWritten() {
        // a small model can answer with an example's title
        assertTrue(runCatching { TaskPrettifyProtocol.parse(answer(title = "Call the notary"), bread) }.isFailure)
        assertTrue(runCatching { TaskPrettifyProtocol.parse(answer(title = "Compra il regalo"), bread) }.isFailure)
        // the same words, as an action, accents and case aside
        val coffee = bread.copy(written = "Devo comprare il caffè", rules = TaskReading("Devo comprare il caffè"))
        assertEquals("Compra il caffe", TaskPrettifyProtocol.parse(answer(title = "Compra il caffe", day = "null", time = "null"), coffee).title)
        // short words alone can't be told apart, and pass
        val tax = bread.copy(written = "I need to pay tax", rules = TaskReading("I need to pay tax"))
        assertEquals("Pay tax", TaskPrettifyProtocol.parse(answer(title = "Pay tax", day = "null", time = "null"), tax).title)
    }

    @Test fun rejectsWhatIsNotExactlyTheFormat() {
        val invalid = listOf(
            answer().replace("\"version\":1", "\"version\":2"),
            answer().replace(",\"location\":null", ""),
            answer().replace("}", ",\"tags\":[]}"),
            answer() + " trailing",
            "```json\n${answer()}\n```",
            "[${answer()}]",
            answer(title = ""), answer(title = "   "),
            answer().replace("\"Ritira il pane\"", "42"),
            answer().replace("\"Ritira il pane\"", "\"Ritira\\nil pane\""),
            answer(day = "\"2026-02-30\""), answer(day = "\"tomorrow\""), answer(day = "\"11/12/2026\""),
            answer(time = "\"7:00\""), answer(time = "\"24:00\""), answer(time = "7"),
            answer(priority = "0"), answer(priority = "4"), answer(priority = "\"1\""),
            answer(location = "3"),
            "x".repeat(TaskPrettifyProtocol.MAX_RESPONSE_CHARS + 1),
        )
        invalid.forEach { raw -> assertTrue(raw.take(120), runCatching { TaskPrettifyProtocol.parse(raw, bread) }.isFailure) }
    }
}
