package com.gabriele.pallino.logic.tasks

import com.gabriele.pallino.data.FakeProjectRepository
import com.gabriele.pallino.data.FakeSettingsRepository
import com.gabriele.pallino.data.FakeSpaceRepository
import com.gabriele.pallino.data.Project
import com.gabriele.pallino.data.ProjectId
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.Recurrence
import com.gabriele.pallino.data.RepeatUnit
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.TaskId
import com.gabriele.pallino.data.ai.AiEngine
import com.gabriele.pallino.data.ai.AiExtraction
import com.gabriele.pallino.data.ai.AiKeyRepository
import com.gabriele.pallino.data.ai.AiPrettify
import com.gabriele.pallino.data.ai.AiProvider
import com.gabriele.pallino.data.ai.AiStep
import com.gabriele.pallino.data.ai.LocalModel
import com.gabriele.pallino.data.ai.LocalModelRepository
import com.gabriele.pallino.data.ai.ModelState
import com.gabriele.pallino.data.ai.PrettifySpace
import com.gabriele.pallino.data.ai.SaveAiKeyResult
import com.gabriele.pallino.data.ai.SavedAiKey
import com.gabriele.pallino.data.ai.TaskExtractionRequest
import com.gabriele.pallino.data.ai.TaskPrettifyRequest
import com.gabriele.pallino.data.ai.TaskReading
import com.gabriele.pallino.data.settings.DayParts
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class PrettifyTaskTest {
    private val zone = ZoneId.of("Europe/Rome")
    private val today = LocalDate.of(2026, 12, 10)
    private val clock = Clock.fixed(today.atTime(10, 49).atZone(zone).toInstant(), zone)
    private val settings = FakeSettingsRepository()
    private val rules = Task(TaskId("t"), SpaceId("home"), "Devo ritirare il pane", day = today.plusDays(1), time = "7:00 AM")

    /** Answers [answer]; keeps what it was asked, and where. */
    private class Ai(var answer: AiPrettify) : AiProvider {
        val asked = mutableListOf<Pair<AiEngine, TaskPrettifyRequest>>()
        override suspend fun extractTasks(engine: AiEngine, request: TaskExtractionRequest) = AiExtraction.Unavailable
        override suspend fun prettifyTask(engine: AiEngine, request: TaskPrettifyRequest): AiPrettify = answer.also { asked += engine to request }
    }

    private class Models(installed: Set<LocalModel> = emptySet()) : LocalModelRepository {
        var refreshed = 0
        override val states = MutableStateFlow(LocalModel.entries.associateWith { ModelState(100, if (it in installed) 100 else 0) })
        override suspend fun refresh() { refreshed++ }
        override suspend fun download(model: LocalModel) = Unit
        override suspend fun remove(model: LocalModel) = Unit
    }

    private class Key(saved: SavedAiKey? = null) : AiKeyRepository {
        val key = MutableStateFlow(saved)
        override fun observeKey() = key
        override suspend fun save(key: String) = SaveAiKeyResult.Saved
        override suspend fun remove() { key.value = null }
    }

    @Test fun theAiGetsWhatWasWrittenWhatTheRulesReadAndWhatResolvesIt() = runTest {
        settings.settings.value = settings.settings.value.copy(dayParts = DayParts(morning = LocalTime.of(9, 0)), localModel = LocalModel.Qwen3Small)
        val ai = Ai(AiPrettify.Success(TaskReading("Ritira il pane", day = today.plusDays(1), time = LocalTime.of(7, 0))))
        val result = PrettifyTask(settings, ai, clock)("devo ritirare il pane domani alle 7", rules, listOf("Forno"))
        val (engine, request) = ai.asked.single()
        // on the phone, as the step isn't delegated
        assertEquals(AiEngine.OnDevice(LocalModel.Qwen3Small), engine)
        assertEquals("devo ritirare il pane domani alle 7", request.written)
        assertEquals(TaskReading("Devo ritirare il pane", day = today.plusDays(1), time = LocalTime.of(7, 0)), request.rules)
        assertEquals(today.atTime(10, 49), request.now)
        assertEquals(zone, request.zone)
        assertEquals(listOf("Forno"), request.places)
        assertEquals(LocalTime.of(9, 0), request.morning)
        val prettified = (result as PrettifyResult.Done).prettified
        assertEquals("Ritira il pane", prettified.applyTo(rules, aiWins = false).title)
    }

    @Test fun inTheCloudWhenTheStepIsDelegated() = runTest {
        settings.settings.value = settings.settings.value.copy(cloudAiSteps = setOf(AiStep.TaskPrettify))
        val ai = Ai(AiPrettify.KeyMissing)
        val prettify = PrettifyTask(settings, ai, clock)
        assertEquals(AiEngine.Cloud, prettify.engine())
        assertEquals(PrettifyResult.Problem(AiPrettify.KeyMissing), prettify("devo ritirare il pane", rules))
        assertEquals(AiEngine.Cloud, ai.asked.single().first)
    }

    @Test fun asWhenItIsWrittenATimeAloneIsTodayAndARepeatStartsOnItsFirstDay() = runTest {
        val ai = Ai(AiPrettify.Success(TaskReading("Chiama Luca", time = LocalTime.of(18, 0))))
        val alone = PrettifyTask(settings, ai, clock)("chiama luca alle 18", rules.copy(title = "Chiama luca", day = today, time = "6:00 PM"))
        assertEquals(today, (alone as PrettifyResult.Done).prettified.ai.day)
        assertTrue(alone.prettified.disagreements.isEmpty())
        val gym = rules.copy(title = "Palestra", day = LocalDate.of(2026, 12, 14), time = "", recurrence = Recurrence(RepeatUnit.Week))
        ai.answer = AiPrettify.Success(TaskReading("Vai in palestra"))
        val repeat = PrettifyTask(settings, ai, clock)("devo andare in palestra ogni lunedì", gym)
        assertEquals(gym.day, (repeat as PrettifyResult.Done).prettified.ai.day)
    }

    @Test fun withoutAiNothingIsAsked() = runTest {
        assertEquals(PrettifyResult.Problem(AiPrettify.Unavailable), PrettifyTask(settings, null, clock)("ritira il pane", rules))
        assertFalse(PrettifyTask(settings, null, clock).observeReady().first())
    }

    @Test fun readyWithTheModelPickedOnThePhoneOrAKeyForTheCloud() = runTest {
        val ai = Ai(AiPrettify.Failed)
        settings.settings.value = settings.settings.value.copy(localModel = LocalModel.Qwen3Small)
        val models = Models(installed = setOf(LocalModel.Gemma4E2B))
        val key = Key()
        val prettify = PrettifyTask(settings, ai, clock, models, key)
        // the other model is there, not the one picked
        assertFalse(prettify.observeReady().first())
        // the files are looked at first: Profile may never have been opened
        assertTrue(models.refreshed > 0)
        models.states.value = models.states.value + (LocalModel.Qwen3Small to ModelState(100, 100))
        assertTrue(prettify.observeReady().first())
        settings.settings.value = settings.settings.value.copy(cloudAiSteps = setOf(AiStep.TaskPrettify))
        assertFalse(prettify.observeReady().first())
        key.key.value = SavedAiKey("0042")
        assertTrue(prettify.observeReady().first())
    }

    @Test fun onSaveOnlyWhenProfileSaysSoAndTheAiIsThere() = runTest {
        val ai = Ai(AiPrettify.Failed)
        val prettify = PrettifyTask(settings, ai, clock, Models(installed = setOf(LocalModel.Gemma4E2B)), Key())
        assertFalse(prettify.onSave())
        settings.settings.value = settings.settings.value.copy(prettifyOnSave = true)
        assertTrue(prettify.onSave())
        assertFalse(prettify.aiWins())
        settings.settings.value = settings.settings.value.copy(prettifyAiWins = true)
        assertTrue(prettify.aiWins())
        assertFalse(PrettifyTask(settings, ai, clock, Models(), Key()).onSave())
    }

    @Test fun theAiKnowsTheSpacesTheirPromptsAndProjectsAndPutsTheTaskInOne() = runTest {
        val personal = Space("Personal", prompt = "Home and family.", id = SpaceId("home"))
        val university = Space("University", prompt = "The thesis comes first.", id = SpaceId("uni"))
        val spaces = FakeSpaceRepository(listOf(personal, university))
        val thesis = Project(ProjectId("tesi"), university.id, "Tesi")
        val projects = FakeProjectRepository(listOf(Project(ProjectId("casa"), personal.id, "Casa"), thesis))
        val written = "rivedere il capitolo 2 della tesi"
        val task = Task(TaskId("t"), personal.id, "Rivedere il capitolo 2 della tesi", projectId = ProjectId("casa"))
        val ai = Ai(AiPrettify.Success(TaskReading("Rivedi il capitolo 2 della tesi", space = "university", project = "tesi")))
        val result = PrettifyTask(settings, ai, clock, spaces = spaces, projects = projects)(written, task)
        val request = ai.asked.single().second
        assertEquals(listOf(PrettifySpace("Personal", "Home and family.", listOf("Casa")), PrettifySpace("University", "The thesis comes first.", listOf("Tesi"))), request.spaces)
        // where the rules put it, by name
        assertEquals("Personal" to "Casa", request.rules.space to request.rules.project)
        // where the AI put it, as the space and project they are
        val prettified = (result as PrettifyResult.Done).prettified
        assertEquals(university.id to thesis.id, prettified.aiSpace to prettified.aiProject)
        assertEquals(university.id to thesis.id, prettified.applyTo(task, aiWins = true).let { it.space to it.projectId })

        // an "&project" not made yet is the rules' project
        PrettifyTask(settings, ai, clock, spaces = spaces, projects = projects)(written, task.copy(projectId = null), projectToken = "spesa")
        assertEquals("spesa", ai.asked.last().second.rules.project)
    }
}
