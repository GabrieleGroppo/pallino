package me.pallino.logic.pool

import me.pallino.data.Person
import me.pallino.data.Project
import me.pallino.data.ProjectId
import me.pallino.data.Space
import me.pallino.data.SpaceId
import me.pallino.data.ai.AiSpace
import kotlinx.coroutines.test.runTest
import me.pallino.data.FakeSettingsRepository
import me.pallino.data.ai.AiEngine
import me.pallino.data.ai.AiExtraction
import me.pallino.data.ai.AiMode
import me.pallino.data.ai.AiProvider
import me.pallino.data.ai.AiTask
import me.pallino.data.ai.TaskExtractionRequest
import me.pallino.data.settings.AppSettings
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

    private val home = Space("Personal", 1, id = SpaceId("home"))
    private val uni = Space("University", 0, id = SpaceId("uni"), people = listOf(Person("Marco Bianchi")))
    private val projects = listOf(Project(ProjectId("p1"), uni.id, "Master thesis"), Project(ProjectId("p2"), home.id, "Bills"))

    private suspend fun read(said: String, mode: AiMode, answer: AiExtraction = AiExtraction.Failed): SpokenTasks {
        val settings = FakeSettingsRepository().apply { settings.value = AppSettings(aiMode = mode) }
        val ai = object : AiProvider {
            override suspend fun extractTasks(engine: AiEngine, request: TaskExtractionRequest): AiExtraction { asked = request; return answer }
        }
        return ReadSpokenTasks(settings, ai, clock)(said, listOf(home, uni), projects, here = uni.id)
    }

    @Test fun withAiOffTheRulesReadItAndNothingIsAsked() = runTest {
        val read = read("Call Luca tomorrow, then buy milk project groceries", AiMode.Off)
        assertNull(asked)
        assertEquals(listOf("Call Luca", "Buy milk"), read.tasks.map { it.task.title })
        assertEquals(LocalDate.of(2026, 11, 3), read.tasks[0].task.day)
        assertEquals("groceries", read.tasks[1].name)
        assertTrue(!read.byAi && read.problem == null)
    }

    @Test fun theCloudIsToldTheSpacesAndSaysWhichOneEachTaskIsFor() = runTest {
        val read = read("fix the intro at 6 and pack", AiMode.Cloud, AiExtraction.Success(listOf(
            AiTask("Fix the intro", evidence = "fix the intro at 6", time = LocalTime.of(18, 0), space = 1, project = "Master thesis"), AiTask("Pack", evidence = "pack", parent = 0),
            AiTask("Pay the gas", evidence = "", space = 0, project = "Bills"), AiTask("pack", evidence = ""),
        )))
        assertEquals(listOf(AiSpace("Personal", projects = listOf("Bills")), AiSpace("University", listOf("Marco Bianchi"), listOf("Master thesis"), here = true)), asked!!.spaces)
        assertEquals("fix the intro at 6 and pack", asked!!.text)
        assertTrue(read.byAi)
        assertEquals("said twice it is one", listOf("Fix the intro", "Pack", "Pay the gas"), read.tasks.map { it.task.title })
        assertEquals(listOf(uni.id, null, home.id), read.tasks.map { it.space })
        assertEquals(listOf("Master thesis", null, "Bills"), read.tasks.map { it.name })
        assertEquals(LocalDate.of(2026, 11, 2), read.tasks[0].task.day)
        assertEquals("fix the intro at 6", read.tasks[0].said)
        assertEquals(0, read.tasks[1].parent)
        // it is no note's
        read.tasks.forEach { assertNull(it.task.noteId); assertEquals("", it.task.source) }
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

    @Test fun aTaskReadAgainIsTheSameWithMoreWordsOrAnotherName() = runTest {
        suspend fun heard(said: String) = read(said, AiMode.Off).tasks
        fun SpokenTask.called(title: String) = copy(task = task.copy(title = title))
        val task = heard("call Luca")
        assertEquals(listOf(0), heard("call Luca tomorrow at 9").among(task))
        assertEquals(listOf(0), task.map { it.called("Phone Luca") }.among(task))
        assertEquals(listOf(null), heard("call Lucas").among(task))
        assertEquals(listOf(null), heard("buy milk").among(task))
        assertEquals(listOf(null), heard("buy milk").map { it.copy(said = "") }.among(task.map { it.copy(said = "") }))
        // two in the same words stay two, each the one it was, whatever their order and their names
        val (a, b) = listOf("Buy milk", "Buy eggs").map { heard("milk and eggs").single().called(it) }
        assertEquals(listOf(1, 0), listOf(b, a).among(listOf(a, b)))
        assertEquals(listOf(0, 1), listOf(a.called("Get milk"), b).among(listOf(a, b)))
        assertEquals(listOf(0, 1, null), listOf(a, b, a).among(listOf(a, b)))
    }
}
