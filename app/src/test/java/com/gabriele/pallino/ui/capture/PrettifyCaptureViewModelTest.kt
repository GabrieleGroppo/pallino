package com.gabriele.pallino.ui.capture

import androidx.lifecycle.ViewModelStore
import com.gabriele.pallino.data.*
import com.gabriele.pallino.data.ai.AiEngine
import com.gabriele.pallino.data.ai.AiExtraction
import com.gabriele.pallino.data.ai.AiPrettify
import com.gabriele.pallino.data.ai.AiProvider
import com.gabriele.pallino.data.ai.LocalModel
import com.gabriele.pallino.data.ai.LocalModelRepository
import com.gabriele.pallino.data.ai.ModelState
import com.gabriele.pallino.data.ai.TaskExtractionRequest
import com.gabriele.pallino.data.ai.TaskPrettifyRequest
import com.gabriele.pallino.data.ai.TaskReading
import com.gabriele.pallino.logic.tasks.PrettifyTask
import com.gabriele.pallino.ui.common.Messages
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PrettifyCaptureViewModelTest {
    private val models = ViewModelStore()
    private val zone = ZoneId.of("Europe/Rome")
    private val today = LocalDate.of(2026, 12, 10)
    private val clock = Clock.fixed(today.atTime(10, 49).atZone(zone).toInstant(), zone)
    private val space = SpaceId("home")
    private val tasks = FakeTaskRepository()
    private val settings = FakeSettingsRepository()
    private val written = "devo ritirare il pane domani alle 7"
    private val rules = Task(TaskId(""), space, "Devo ritirare il pane", day = today.plusDays(1), time = "7:00 AM")
    private val tidy = TaskReading("Ritira il pane", day = today.plusDays(1), time = LocalTime.of(7, 0))

    @Before fun setMain() { Dispatchers.setMain(StandardTestDispatcher()) }
    @After fun clear() { models.clear(); Dispatchers.resetMain() }

    /** Answers [answer] once [gate] opens; keeps what it was asked. */
    private class Ai(var answer: AiPrettify) : AiProvider {
        val asked = mutableListOf<TaskPrettifyRequest>()
        var gate: CompletableDeferred<Unit>? = null
        override suspend fun extractTasks(engine: AiEngine, request: TaskExtractionRequest) = AiExtraction.Unavailable
        override suspend fun prettifyTask(engine: AiEngine, request: TaskPrettifyRequest): AiPrettify {
            asked += request
            gate?.await()
            return answer
        }
    }

    /** The model picked (Gemma, the default) on the phone. */
    private class Installed : LocalModelRepository {
        override val states = MutableStateFlow(LocalModel.entries.associateWith { ModelState(100, 100) })
        override suspend fun refresh() = Unit
        override suspend fun download(model: LocalModel) = Unit
        override suspend fun remove(model: LocalModel) = Unit
    }

    private fun TestScope.model(
        ai: Ai,
        spaces: FakeSpaceRepository = FakeSpaceRepository(listOf(Space("Home", 0, id = space))),
        projects: FakeProjectRepository = FakeProjectRepository(),
    ): Pair<CaptureViewModel, Messages> {
        val messages = Messages(backgroundScope)
        val model = CaptureViewModel(
            tasks, FakeNoteRepository(), spaces, projects, FakePlaceRepository(),
            settings, messages, prettify = PrettifyTask(settings, ai, clock, Installed(), spaces = spaces, projects = projects),
            background = backgroundScope,
        )
        models.put("capture", model)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect() }
        runCurrent()
        return model to messages
    }

    @Test fun prettifyWaitsForTheAiThenShowsItsReadingOfWhatIsWritten() = runTest {
        val ai = Ai(AiPrettify.Success(tidy)).apply { gate = CompletableDeferred() }
        val (model, _) = model(ai)
        assertTrue(model.uiState.value.prettifyReady)
        model.onAction(CaptureAction.Prettify(written, rules))
        runCurrent()
        assertEquals(written, model.uiState.value.prettifying)
        assertFalse(model.uiState.value.prettifyInCloud)
        assertNull(model.uiState.value.prettified)
        ai.gate!!.complete(Unit)
        runCurrent()
        val prettified = model.uiState.value.prettified!!
        assertNull(model.uiState.value.prettifying)
        assertEquals(written, prettified.written)
        assertEquals("Ritira il pane", prettified.applyTo(rules, model.uiState.value.prettifyAiWins).title)
        // nothing is saved until it is sent
        assertTrue(tasks.tasks.value.isEmpty())
    }

    @Test fun theReadingOfOneTaskCanBePickedThereAndPutAway() = runTest {
        val (model, _) = model(Ai(AiPrettify.Success(tidy.copy(time = LocalTime.of(19, 0)))))
        model.onAction(CaptureAction.Prettify(written, rules))
        runCurrent()
        // the AI's reading first, whatever Profile says for the tasks tidied as they are saved
        assertFalse(settings.settings.value.prettifyAiWins)
        assertTrue(model.uiState.value.prettifyAiWins)
        model.onAction(CaptureAction.PrettifyChoice(aiWins = false))
        runCurrent()
        assertFalse(model.uiState.value.prettifyAiWins)
        model.onAction(CaptureAction.PrettifyDismissed)
        runCurrent()
        assertNull(model.uiState.value.prettified)
        // the next task starts from the AI's again
        model.onAction(CaptureAction.Prettify(written, rules))
        runCurrent()
        assertTrue(model.uiState.value.prettifyAiWins)
    }

    @Test fun cancellingTheWaitLeavesNothing() = runTest {
        val ai = Ai(AiPrettify.Success(tidy)).apply { gate = CompletableDeferred() }
        val (model, _) = model(ai)
        model.onAction(CaptureAction.Prettify(written, rules))
        runCurrent()
        model.onAction(CaptureAction.PrettifyDismissed)
        ai.gate!!.complete(Unit)
        runCurrent()
        assertNull(model.uiState.value.prettifying)
        assertNull(model.uiState.value.prettified)
    }

    @Test fun aProblemIsToldAndATaskAlreadyTidyToo() = runTest {
        val ai = Ai(AiPrettify.KeyMissing)
        val (model, messages) = model(ai)
        model.onAction(CaptureAction.Prettify(written, rules))
        runCurrent()
        assertEquals(prettifyProblem(AiPrettify.KeyMissing), messages.current.value?.text)
        assertNull(model.uiState.value.prettified)
        ai.answer = AiPrettify.Success(Prettify.readingOf(rules))
        model.onAction(CaptureAction.Prettify(written, rules))
        runCurrent()
        assertEquals("Already tidy: the AI reads it as written", messages.current.value?.text)
        assertNull(model.uiState.value.prettified)
    }

    @Test fun asTasksAreSavedTheyAreTidiedWithUndo() = runTest {
        settings.settings.value = settings.settings.value.copy(prettifyOnSave = true)
        val ai = Ai(AiPrettify.Success(tidy))
        val (model, messages) = model(ai)
        model.onAction(CaptureAction.TaskWritten(rules, null, written = written))
        runCurrent()
        val saved = tasks.tasks.value.single()
        assertEquals("Ritira il pane", saved.title)
        // what was written is on its page
        assertEquals(written, saved.source)
        assertEquals(written, ai.asked.single().written)
        val toast = messages.current.value!!
        assertEquals("Prettified: Ritira il pane", toast.text)
        assertEquals("Undo", toast.action)
        messages.act(toast.id)
        runCurrent()
        assertEquals(rules.copy(id = saved.id), tasks.tasks.value.single())
    }

    @Test fun aTaskPutInAnotherSpaceAsItIsSavedSaysWhere() = runTest {
        settings.settings.value = settings.settings.value.copy(prettifyOnSave = true, prettifyAiWins = true)
        val university = SpaceId("uni")
        val spaces = FakeSpaceRepository(listOf(Space("Home", 0, id = space), Space("University", 1, "The thesis comes first.", id = university)))
        val projects = FakeProjectRepository(listOf(Project(ProjectId("tesi"), university, "Tesi")))
        val ai = Ai(AiPrettify.Success(TaskReading("Rivedi il capitolo 2 della tesi", space = "University", project = "Tesi")))
        val (model, messages) = model(ai, spaces, projects)
        val thesis = Task(TaskId(""), space, "Rivedere il capitolo 2 della tesi")
        model.onAction(CaptureAction.TaskWritten(thesis, null, written = "rivedere il capitolo 2 della tesi"))
        runCurrent()
        // the AI saw every space, with its prompt and projects
        assertEquals(listOf("Home", "University"), ai.asked.single().spaces.map { it.name })
        val saved = tasks.tasks.value.single()
        assertEquals(university to ProjectId("tesi"), saved.space to saved.projectId)
        val toast = messages.current.value!!
        assertEquals("Prettified: Rivedi il capitolo 2 della tesi · in University", toast.text)
        // Undo puts it back where it was written
        messages.act(toast.id)
        runCurrent()
        assertEquals(space to null, tasks.tasks.value.single().let { it.space to it.projectId })
    }

    @Test fun heardTasksAreTidiedToo() = runTest {
        settings.settings.value = settings.settings.value.copy(prettifyOnSave = true)
        val ai = Ai(AiPrettify.Success(tidy))
        val (model, _) = model(ai)
        model.onAction(CaptureAction.TasksHeard(listOf(written)))
        runCurrent()
        assertEquals("Ritira il pane", tasks.tasks.value.single().title)
    }

    @Test fun whereTheyDisagreeTheRulesWinUnlessProfileSaysTheAi() = runTest {
        settings.settings.value = settings.settings.value.copy(prettifyOnSave = true)
        val ai = Ai(AiPrettify.Success(tidy.copy(time = LocalTime.of(19, 0))))
        val (model, messages) = model(ai)
        model.onAction(CaptureAction.TaskWritten(rules, null, written = written))
        runCurrent()
        assertEquals(rules.copy(id = tasks.tasks.value.single().id), tasks.tasks.value.single())
        assertNull(messages.current.value)
        settings.settings.value = settings.settings.value.copy(prettifyAiWins = true)
        model.onAction(CaptureAction.TaskWritten(rules, null, written = written))
        runCurrent()
        val tidied = tasks.tasks.value.first()
        assertEquals("Ritira il pane", tidied.title)
        assertEquals("7:00 PM", tidied.time)
    }

    @Test fun notTidiedAgainNorWhenProfileSaysNo() = runTest {
        val ai = Ai(AiPrettify.Success(tidy))
        val (model, _) = model(ai)
        model.onAction(CaptureAction.TaskWritten(rules, null, written = written))
        runCurrent()
        settings.settings.value = settings.settings.value.copy(prettifyOnSave = true)
        model.onAction(CaptureAction.TaskWritten(rules.copy(title = "Ritira il pane"), null, written = written, tidied = true))
        runCurrent()
        assertTrue(ai.asked.isEmpty())
        assertEquals(listOf("Ritira il pane", "Devo ritirare il pane"), tasks.tasks.value.map { it.title })
    }

    @Test fun aTaskChangedWhileTheAiReadsItStaysAsTheUserLeftIt() = runTest {
        settings.settings.value = settings.settings.value.copy(prettifyOnSave = true)
        val ai = Ai(AiPrettify.Success(tidy)).apply { gate = CompletableDeferred() }
        val (model, messages) = model(ai)
        model.onAction(CaptureAction.TaskWritten(rules, null, written = written))
        runCurrent()
        val changed = tasks.tasks.value.single().copy(title = "Pane e latte")
        tasks.update(changed)
        ai.gate!!.complete(Unit)
        runCurrent()
        assertEquals(changed, tasks.tasks.value.single())
        assertNull(messages.current.value)
    }

    @Test fun onlyWhatCanBeSetRightIsToldAsTasksAreSaved() = runTest {
        settings.settings.value = settings.settings.value.copy(prettifyOnSave = true)
        val ai = Ai(AiPrettify.Offline)
        val (model, messages) = model(ai)
        model.onAction(CaptureAction.TaskWritten(rules, null, written = written))
        runCurrent()
        assertNull(messages.current.value)
        ai.answer = AiPrettify.KeyRejected
        model.onAction(CaptureAction.TaskWritten(rules, null, written = written))
        runCurrent()
        assertEquals("Not prettified. " + prettifyProblem(AiPrettify.KeyRejected), messages.current.value?.text)
        assertEquals(listOf("Devo ritirare il pane", "Devo ritirare il pane"), tasks.tasks.value.map { it.title })
    }

    private object Prettify {
        fun readingOf(task: Task) = com.gabriele.pallino.logic.tasks.Prettified.readingOf(task)
    }
}
