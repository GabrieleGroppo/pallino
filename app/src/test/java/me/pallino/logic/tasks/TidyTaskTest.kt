package me.pallino.logic.tasks

import me.pallino.data.FakeProjectRepository
import me.pallino.data.FakeSettingsRepository
import me.pallino.data.FakeSpaceRepository
import me.pallino.data.Project
import me.pallino.data.ProjectId
import me.pallino.data.Space
import me.pallino.data.Recurrence
import me.pallino.data.RepeatUnit
import me.pallino.data.SpaceId
import me.pallino.data.Task
import me.pallino.data.TaskId
import me.pallino.data.ai.AiEngine
import me.pallino.data.ai.CloudAi
import me.pallino.data.ai.AiExtraction
import me.pallino.data.ai.AiKeyRepository
import me.pallino.data.ai.AiTidy
import me.pallino.data.ai.AiProvider
import me.pallino.data.ai.AiStep
import me.pallino.data.ai.AiMode
import me.pallino.data.ai.LocalModel
import me.pallino.data.ai.LocalModelRepository
import me.pallino.data.ai.ModelState
import me.pallino.data.ai.TidySpace
import me.pallino.data.ai.SaveAiKeyResult
import me.pallino.data.ai.SavedAiKey
import me.pallino.data.ai.TaskExtractionRequest
import me.pallino.data.ai.TaskTidyRequest
import me.pallino.data.ai.TaskReading
import me.pallino.data.settings.AppSettings
import me.pallino.data.settings.DayParts
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class TidyTaskTest {
    private val zone = ZoneId.of("Europe/Rome")
    private val today = LocalDate.of(2026, 12, 10)
    private val clock = Clock.fixed(today.atTime(10, 49).atZone(zone).toInstant(), zone)
    private val settings = FakeSettingsRepository().apply { settings.value = AppSettings(aiMode = AiMode.OnDevice) }
    private val rules = Task(TaskId("t"), SpaceId("home"), "Devo ritirare il pane", day = today.plusDays(1), time = "7:00 AM")

    /** Answers [answer]; keeps what it was asked, and where. */
    private class Ai(var answer: AiTidy) : AiProvider {
        val asked = mutableListOf<Pair<AiEngine, TaskTidyRequest>>()
        override suspend fun extractTasks(engine: AiEngine, request: TaskExtractionRequest) = AiExtraction.Unavailable
        override suspend fun tidyTask(engine: AiEngine, request: TaskTidyRequest): AiTidy = answer.also { asked += engine to request }
    }

    private class Models(installed: Set<LocalModel> = emptySet()) : LocalModelRepository {
        var refreshed = 0
        override val states = MutableStateFlow(LocalModel.entries.associateWith { ModelState(100, if (it in installed) 100 else 0) })
        override suspend fun refresh() { refreshed++ }
        override suspend fun download(model: LocalModel) = Unit
        override suspend fun remove(model: LocalModel) = Unit
    }

    private class Keys(vararg saved: Pair<CloudAi, SavedAiKey>) : AiKeyRepository {
        val keys = MutableStateFlow(mapOf(*saved))
        override fun observeKeys() = keys
        override suspend fun save(service: CloudAi, key: String) = SaveAiKeyResult.Saved
        override suspend fun remove(service: CloudAi) { keys.value -= service }
    }

    @Test fun theAiGetsWhatWasWrittenWhatTheRulesReadAndWhatResolvesIt() = runTest {
        settings.settings.value = settings.settings.value.copy(dayParts = DayParts(morning = LocalTime.of(9, 0)), localModel = LocalModel.Qwen3Small)
        val ai = Ai(AiTidy.Success(TaskReading("Ritira il pane", day = today.plusDays(1), time = LocalTime.of(7, 0))))
        val result = TidyTask(settings, ai, clock)("devo ritirare il pane domani alle 7", rules, listOf("Forno"))
        val (engine, request) = ai.asked.single()
        // on the phone, as the step isn't delegated
        assertEquals(AiEngine.OnDevice(LocalModel.Qwen3Small), engine)
        assertEquals("devo ritirare il pane domani alle 7", request.written)
        assertEquals(TaskReading("Devo ritirare il pane", day = today.plusDays(1), time = LocalTime.of(7, 0)), request.rules)
        assertEquals(today.atTime(10, 49), request.now)
        assertEquals(zone, request.zone)
        assertEquals(listOf("Forno"), request.places)
        assertEquals(LocalTime.of(9, 0), request.morning)
        val tidied = (result as TidyResult.Done).tidied
        assertEquals("Ritira il pane", tidied.applyTo(rules, aiWins = false).title)
    }

    @Test fun inTheCloudWhenTheStepIsDelegated() = runTest {
        settings.settings.value = settings.settings.value.copy(aiMode = AiMode.Cloud)
        val ai = Ai(AiTidy.KeyMissing)
        val tidy = TidyTask(settings, ai, clock)
        assertEquals(AiEngine.Cloud(CloudAi.Google), tidy.engine())
        assertEquals(TidyResult.Problem(AiTidy.KeyMissing), tidy("devo ritirare il pane", rules))
        assertEquals(AiEngine.Cloud(CloudAi.Google), ai.asked.single().first)
    }

    @Test fun asWhenItIsWrittenATimeAloneIsTodayAndARepeatStartsOnItsFirstDay() = runTest {
        val ai = Ai(AiTidy.Success(TaskReading("Chiama Luca", time = LocalTime.of(18, 0))))
        val alone = TidyTask(settings, ai, clock)("chiama luca alle 18", rules.copy(title = "Chiama luca", day = today, time = "6:00 PM"))
        assertEquals(today, (alone as TidyResult.Done).tidied.ai.day)
        assertTrue(alone.tidied.disagreements.isEmpty())
        val gym = rules.copy(title = "Palestra", day = LocalDate.of(2026, 12, 14), time = "", recurrence = Recurrence(RepeatUnit.Week))
        ai.answer = AiTidy.Success(TaskReading("Vai in palestra"))
        val repeat = TidyTask(settings, ai, clock)("devo andare in palestra ogni lunedì", gym)
        assertEquals(gym.day, (repeat as TidyResult.Done).tidied.ai.day)
    }

    @Test fun withoutAiNothingIsAsked() = runTest {
        assertEquals(TidyResult.Problem(AiTidy.Unavailable), TidyTask(settings, null, clock)("ritira il pane", rules))
        assertFalse(TidyTask(settings, null, clock).observeReady().first())
    }

    @Test fun readyWithTheModelPickedOnThePhoneOrAKeyForTheCloud() = runTest {
        val ai = Ai(AiTidy.Failed)
        settings.settings.value = settings.settings.value.copy(localModel = LocalModel.Qwen3Small)
        val models = Models(installed = setOf(LocalModel.Gemma4E2B))
        val key = Keys()
        val tidy = TidyTask(settings, ai, clock, models, key)
        // the other model is there, not the one picked
        assertFalse(tidy.observeReady().first())
        // the files are looked at first: Profile may never have been opened
        assertTrue(models.refreshed > 0)
        models.states.value = models.states.value + (LocalModel.Qwen3Small to ModelState(100, 100))
        assertTrue(tidy.observeReady().first())
        settings.settings.value = settings.settings.value.copy(aiMode = AiMode.Cloud)
        assertFalse(tidy.observeReady().first())
        key.keys.value = mapOf(CloudAi.Google to SavedAiKey("0042"))
        assertTrue(tidy.observeReady().first())
        // the key of a service is no use to the other
        settings.settings.value = settings.settings.value.copy(cloudAi = CloudAi.Mistral)
        assertFalse(tidy.observeReady().first())
        key.keys.value += CloudAi.Mistral to SavedAiKey("0043")
        assertTrue(tidy.observeReady().first())
        // AI off in Profile: never, and nothing is asked
        settings.settings.value = settings.settings.value.copy(aiMode = AiMode.Off)
        assertFalse(tidy.observeReady().first())
        assertEquals(TidyResult.Problem(AiTidy.Unavailable), tidy("ritira il pane", rules))
        assertTrue(ai.asked.isEmpty())
    }

    @Test fun onSaveOnlyWhenProfileSaysSoAndTheAiIsThere() = runTest {
        val ai = Ai(AiTidy.Failed)
        val tidy = TidyTask(settings, ai, clock, Models(installed = setOf(LocalModel.Gemma4E2B)), Keys())
        assertFalse(tidy.onSave())
        settings.settings.value = settings.settings.value.copy(tidyOnSave = true)
        assertTrue(tidy.onSave())
        assertFalse(tidy.aiWins())
        settings.settings.value = settings.settings.value.copy(tidyAiWins = true)
        assertTrue(tidy.aiWins())
        assertFalse(TidyTask(settings, ai, clock, Models(), Keys()).onSave())
    }

    @Test fun theAiKnowsTheSpacesTheirPromptsAndProjectsAndPutsTheTaskInOne() = runTest {
        val personal = Space("Personal", prompt = "Home and family.", id = SpaceId("home"))
        val university = Space("University", prompt = "The thesis comes first.", id = SpaceId("uni"))
        val spaces = FakeSpaceRepository(listOf(personal, university))
        val thesis = Project(ProjectId("tesi"), university.id, "Tesi")
        val projects = FakeProjectRepository(listOf(Project(ProjectId("casa"), personal.id, "Casa"), thesis))
        val written = "rivedere il capitolo 2 della tesi"
        val task = Task(TaskId("t"), personal.id, "Rivedere il capitolo 2 della tesi", projectId = ProjectId("casa"))
        val ai = Ai(AiTidy.Success(TaskReading("Rivedi il capitolo 2 della tesi", space = "university", project = "tesi")))
        val result = TidyTask(settings, ai, clock, spaces = spaces, projects = projects)(written, task)
        val request = ai.asked.single().second
        assertEquals(listOf(TidySpace("Personal", "Home and family.", listOf("Casa")), TidySpace("University", "The thesis comes first.", listOf("Tesi"))), request.spaces)
        // where the rules put it, by name
        assertEquals("Personal" to "Casa", request.rules.space to request.rules.project)
        // where the AI put it, as the space and project they are
        val tidied = (result as TidyResult.Done).tidied
        assertEquals(university.id to thesis.id, tidied.aiSpace to tidied.aiProject)
        assertEquals(university.id to thesis.id, tidied.applyTo(task, aiWins = true).let { it.space to it.projectId })

        // an "&project" not made yet is the rules' project
        TidyTask(settings, ai, clock, spaces = spaces, projects = projects)(written, task.copy(projectId = null), projectToken = "spesa")
        assertEquals("spesa", ai.asked.last().second.rules.project)
    }
}
