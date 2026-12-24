package me.pallino.logic.pool

import kotlinx.coroutines.test.runTest
import me.pallino.data.FakeSettingsRepository
import me.pallino.data.FakeTaskRepository
import me.pallino.data.PERSONAL
import me.pallino.data.ai.AiEngine
import me.pallino.data.ai.AiExtraction
import me.pallino.data.ai.AiMode
import me.pallino.data.ai.AiProvider
import me.pallino.data.ai.AiTask
import me.pallino.data.ai.TaskExtractionRequest
import me.pallino.data.settings.AppSettings
import me.pallino.data.settings.DayParts
import me.pallino.logic.notes.ExtractNoteTasks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class ReadSpokenTasksTest {
    private val clock = Clock.fixed(Instant.parse("2026-11-02T10:00:00Z"), ZoneId.of("Europe/Rome"))
    private var asked: TaskExtractionRequest? = null

    private suspend fun read(said: String, mode: AiMode, answer: AiExtraction = AiExtraction.Failed): SpokenTasks {
        val settings = FakeSettingsRepository().apply { settings.value = AppSettings(aiMode = mode) }
        val ai = object : AiProvider {
            override suspend fun extractTasks(engine: AiEngine, request: TaskExtractionRequest): AiExtraction { asked = request; return answer }
        }
        return ReadSpokenTasks(ExtractNoteTasks(settings, FakeTaskRepository(), ai, clock), clock)(said, PERSONAL, listOf("Master thesis"), DayParts())
    }

    @Test fun withAiOffTheRulesReadItAndNothingIsAsked() = runTest {
        val read = read("Call Luca tomorrow, then buy milk project groceries", AiMode.Off)
        assertNull(asked)
        assertEquals(listOf("Call Luca", "Buy milk"), read.tasks.map { it.task.title })
        assertEquals(LocalDate.of(2026, 11, 3), read.tasks[0].task.day)
        assertEquals("groceries", read.tasks[1].name)
        assertTrue(!read.byAi && read.problem == null)
    }

    @Test fun theCloudReadsItWithTheProjectsMarked() = runTest {
        val read = read("fix the intro in the project master thesis at 6 and pack", AiMode.Cloud, AiExtraction.Success(listOf(
            AiTask("Fix the intro", evidence = "fix the intro in the", time = LocalTime.of(18, 0), tags = listOf("Master-thesis")), AiTask("Pack", evidence = "pack", parent = 0),
        )))
        assertTrue("#Master-thesis" in asked!!.text)
        assertTrue(read.byAi)
        assertEquals("Master-thesis", read.tasks[0].name)
        assertEquals(LocalDate.of(2026, 11, 2), read.tasks[0].task.day)
        assertEquals(0, read.tasks[1].parent)
        // it is no note's
        read.tasks.forEach { assertNull(it.task.noteId); assertEquals(emptyList<String>(), it.task.tags) }
    }

    @Test fun whatThePhonesModelLeavesOutIsInTheWordsItQuotes() = runTest {
        val read = read("call Marta tomorrow at 18:00 urgent and buy milk", AiMode.OnDevice, AiExtraction.Success(listOf(
            AiTask("Call Marta", evidence = "call Marta tomorrow at 18:00 urgent"), AiTask("Buy milk", evidence = "buy milk"),
        )))
        val call = read.tasks[0].task
        assertEquals(listOf(LocalDate.of(2026, 11, 3), 1), listOf(call.day, call.prio))
        assertTrue(call.time.isNotEmpty())
        assertEquals(4, read.tasks[1].task.prio)
    }

    @Test fun whenTheAiCannotTheRulesDoAndItIsSaid() = runTest {
        val read = read("Buy milk", AiMode.Cloud, AiExtraction.Offline)
        assertEquals(AiExtraction.Offline, read.problem)
        assertEquals("Buy milk", read.tasks.single().task.title)
    }

    @Test fun oneLeftOutTakesNoOtherWithIt() = runTest {
        val all = read("One thing, then two things, then three things", AiMode.Off).tasks.mapIndexed { i, t -> t.copy(parent = if (i == 2) 1 else null) }
        assertEquals(listOf(null, 0), all.without(0).map { it.parent })
        assertEquals(listOf(null, null), all.without(1).map { it.parent })
        assertEquals(4, all.and(all).last().parent)
    }
}
