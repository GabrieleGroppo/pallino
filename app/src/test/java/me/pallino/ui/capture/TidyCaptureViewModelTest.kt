package me.pallino.ui.capture

import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModelStore
import me.pallino.data.*
import me.pallino.data.ai.AiEngine
import me.pallino.data.ai.AiExtraction
import me.pallino.data.ai.AiTidy
import me.pallino.data.ai.AiProvider
import me.pallino.data.ai.LocalModel
import me.pallino.data.ai.LocalModelRepository
import me.pallino.data.ai.ModelState
import me.pallino.data.ai.TaskExtractionRequest
import me.pallino.data.ai.TaskTidyRequest
import me.pallino.data.ai.TaskReading
import me.pallino.logic.tasks.TidyTask
import me.pallino.ui.common.Messages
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
class TidyCaptureViewModelTest {
    private val models = ViewModelStore()
    private val zone = ZoneId.of("Europe/Rome")
    private val today = LocalDate.of(2026, 12, 10)
    private val clock = Clock.fixed(today.atTime(10, 49).atZone(zone).toInstant(), zone)
    private val space = SpaceId("home")
    private val tasks = FakeTaskRepository()
    private val settings = FakeSettingsRepository().apply { settings.value = me.pallino.data.settings.AppSettings(aiMode = me.pallino.data.ai.AiMode.OnDevice) }
    private val written = "devo ritirare il pane domani alle 7"
    private val rules = Task(TaskId(""), space, "Devo ritirare il pane", day = today.plusDays(1), time = "7:00 AM")
    private val tidy = TaskReading("Ritira il pane", day = today.plusDays(1), time = LocalTime.of(7, 0))

    @Before fun setMain() { Dispatchers.setMain(StandardTestDispatcher()) }
    @After fun clear() { models.clear(); Dispatchers.resetMain() }

    /** Answers [answer] once [gate] opens; keeps what it was asked. */
    private class Ai(var answer: AiTidy) : AiProvider {
        val asked = mutableListOf<TaskTidyRequest>()
        var gate: CompletableDeferred<Unit>? = null
        override suspend fun extractTasks(engine: AiEngine, request: TaskExtractionRequest) = AiExtraction.Unavailable
        override suspend fun tidyTask(engine: AiEngine, request: TaskTidyRequest): AiTidy {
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
            tasks, FakeNoteRepository(), spaces, projects,
            settings, messages, tidy = TidyTask(settings, ai, clock, Installed(), spaces = spaces, projects = projects),
            background = backgroundScope, clock = clock,
        )
        models.put("capture", model)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect() }
        runCurrent()
        return model to messages
    }

    /** [text] written on Add, as the user does before Tidy. */
    private fun CaptureViewModel.write(text: String) = apply { draft.type(TextFieldValue(text), note = false) }

    @Test fun tidyWaitsForTheAiThenItsReadingIsTheTaskOnAdd() = runTest {
        val ai = Ai(AiTidy.Success(tidy)).apply { gate = CompletableDeferred() }
        val (model, messages) = model(ai)
        assertTrue(model.uiState.value.tidyReady)
        model.write(written).onAction(CaptureAction.Tidy(written, rules))
        runCurrent()
        assertEquals(written, model.uiState.value.tidying)
        assertFalse(model.uiState.value.tidyInCloud)
        assertEquals(written, model.draft.text.text)
        ai.gate!!.complete(Unit)
        runCurrent()
        assertNull(model.uiState.value.tidying)
        // in Add's words, to be changed as any task: what both read stays as it was written
        assertEquals("Ritira il pane domani alle 7", model.draft.text.text)
        assertEquals(written, model.draft.asWritten?.text?.text)
        val toast = messages.current.value!!
        assertEquals("Tidied" to "As written", toast.text to toast.action)
        // nothing is saved until it is sent, and Undo is a step back
        assertTrue(tasks.tasks.value.isEmpty())
        model.draft.undo(note = false, back = true)
        assertEquals(written, model.draft.text.text)
    }

    @Test fun aNotesTaskIsTidiedInTheNotesSpaceAndProject() = runTest {
        val work = Space("Work", 1, id = SpaceId("work"))
        val thesis = Project(ProjectId("p"), work.id, "Thesis")
        val ai = Ai(AiTidy.Success(tidy.copy(space = "Work", project = "Thesis")))
        val (model, _) = model(ai, FakeSpaceRepository(listOf(Space("Home", 0, id = space), work)), FakeProjectRepository(listOf(thesis)))
        model.draft.forNote = NoteTarget(NoteId("n"), 0)
        model.write(written).onAction(CaptureAction.Tidy(written, rules))
        runCurrent()
        assertEquals("Ritira il pane domani alle 7", model.draft.text.text)
        assertEquals(null, model.draft.projectId)
        assertEquals(space, model.uiState.value.space?.id)
    }

    @Test fun asWrittenPutsItBackAndTidyAgainNeedsNoAi() = runTest {
        val ai = Ai(AiTidy.Success(tidy.copy(time = LocalTime.of(19, 0))))
        val (model, messages) = model(ai)
        model.write(written).onAction(CaptureAction.Tidy(written, rules))
        runCurrent()
        assertEquals("Ritira il pane domani at 19:00", model.draft.text.text)
        // from the toast, or from Tidy on the bar
        messages.act(messages.current.value!!.id)
        runCurrent()
        assertEquals(written, model.draft.text.text)
        assertNull(model.draft.asWritten)
        model.onAction(CaptureAction.Tidy(written, rules))
        runCurrent()
        assertEquals("Ritira il pane domani at 19:00", model.draft.text.text)
        assertEquals(1, ai.asked.size)
        model.onAction(CaptureAction.AsWritten)
        assertEquals(written, model.draft.text.text)
        // emptied, nothing is as it was written any more
        model.onAction(CaptureAction.Tidy(written, rules))
        runCurrent()
        model.draft.type(TextFieldValue(""), note = false)
        assertNull(model.draft.asWritten)
    }

    @Test fun putInAnotherSpaceAndProjectAddGoesThere() = runTest {
        val university = SpaceId("uni")
        val spaces = FakeSpaceRepository(listOf(Space("Home", 0, id = space), Space("University", 1, "The thesis comes first.", id = university)))
        val projects = FakeProjectRepository(listOf(Project(ProjectId("tesi"), university, "Tesi")))
        val ai = Ai(AiTidy.Success(TaskReading("Rivedi il capitolo 2 della tesi", deadline = today.plusDays(1), space = "University", project = "Tesi")))
        val (model, messages) = model(ai, spaces, projects)
        val thesis = "rivedere il capitolo 2 della tesi entro venerdì"
        model.write(thesis).onAction(CaptureAction.Tidy(thesis, Task(TaskId(""), space, "Rivedere il capitolo 2 della tesi", deadline = today.plusDays(1))))
        runCurrent()
        assertEquals("Rivedi il capitolo 2 della tesi entro venerdì", model.draft.text.text)
        assertEquals(university, model.uiState.value.space?.id)
        assertEquals(ProjectId("tesi"), model.draft.projectId)
        assertEquals("Tidied · in University › Tesi", messages.current.value?.text)
        // back where it was written
        model.onAction(CaptureAction.AsWritten)
        runCurrent()
        assertEquals(space, model.uiState.value.space?.id)
        assertNull(model.draft.projectId)
        assertEquals(thesis, model.draft.text.text)
    }

    @Test fun wordsChangedWhileTheAiReadsThemAreTheUsers() = runTest {
        val ai = Ai(AiTidy.Success(tidy)).apply { gate = CompletableDeferred() }
        val (model, _) = model(ai)
        model.write(written).onAction(CaptureAction.Tidy(written, rules))
        runCurrent()
        model.write("$written e il latte")
        ai.gate!!.complete(Unit)
        runCurrent()
        assertEquals("$written e il latte", model.draft.text.text)
        assertNull(model.draft.asWritten)
    }

    @Test fun cancellingTheWaitLeavesNothing() = runTest {
        val ai = Ai(AiTidy.Success(tidy)).apply { gate = CompletableDeferred() }
        val (model, _) = model(ai)
        model.write(written).onAction(CaptureAction.Tidy(written, rules))
        runCurrent()
        model.onAction(CaptureAction.TidyDismissed)
        ai.gate!!.complete(Unit)
        runCurrent()
        assertNull(model.uiState.value.tidying)
        assertEquals(written, model.draft.text.text)
        assertNull(model.draft.asWritten)
    }

    @Test fun aProblemIsToldAndATaskAlreadyTidyToo() = runTest {
        val ai = Ai(AiTidy.KeyMissing)
        val (model, messages) = model(ai)
        model.write(written).onAction(CaptureAction.Tidy(written, rules))
        runCurrent()
        assertEquals(tidyProblem(AiTidy.KeyMissing), messages.current.value?.text)
        assertNull(model.draft.asWritten)
        ai.answer = AiTidy.Success(Tidy.readingOf(rules))
        model.onAction(CaptureAction.Tidy(written, rules))
        runCurrent()
        assertEquals("Already tidy: the AI reads it as written", messages.current.value?.text)
        assertEquals(written, model.draft.text.text)
        assertNull(model.draft.asWritten)
    }

    @Test fun asTasksAreSavedTheyAreTidiedWithUndo() = runTest {
        settings.settings.value = settings.settings.value.copy(tidyOnSave = true)
        val ai = Ai(AiTidy.Success(tidy))
        val (model, messages) = model(ai)
        model.onAction(CaptureAction.TaskWritten(rules, null, written = written))
        runCurrent()
        val saved = tasks.tasks.value.single()
        assertEquals("Ritira il pane", saved.title)
        // what was written is on its page
        assertEquals(written, saved.source)
        assertEquals(written, ai.asked.single().written)
        val toast = messages.current.value!!
        assertEquals("Tidied: Ritira il pane", toast.text)
        assertEquals("Undo", toast.action)
        messages.act(toast.id)
        runCurrent()
        assertEquals(rules.copy(id = saved.id), tasks.tasks.value.single())
    }

    @Test fun aTaskPutInAnotherSpaceAsItIsSavedSaysWhere() = runTest {
        settings.settings.value = settings.settings.value.copy(tidyOnSave = true, tidyAiWins = true)
        val university = SpaceId("uni")
        val spaces = FakeSpaceRepository(listOf(Space("Home", 0, id = space), Space("University", 1, "The thesis comes first.", id = university)))
        val projects = FakeProjectRepository(listOf(Project(ProjectId("tesi"), university, "Tesi")))
        val ai = Ai(AiTidy.Success(TaskReading("Rivedi il capitolo 2 della tesi", space = "University", project = "Tesi")))
        val (model, messages) = model(ai, spaces, projects)
        val thesis = Task(TaskId(""), space, "Rivedere il capitolo 2 della tesi")
        model.onAction(CaptureAction.TaskWritten(thesis, null, written = "rivedere il capitolo 2 della tesi"))
        runCurrent()
        // the AI saw every space, with its prompt and projects
        assertEquals(listOf("Home", "University"), ai.asked.single().spaces.map { it.name })
        val saved = tasks.tasks.value.single()
        assertEquals(university to ProjectId("tesi"), saved.space to saved.projectId)
        val toast = messages.current.value!!
        assertEquals("Tidied: Rivedi il capitolo 2 della tesi · in University", toast.text)
        // Undo puts it back where it was written
        messages.act(toast.id)
        runCurrent()
        assertEquals(space to null, tasks.tasks.value.single().let { it.space to it.projectId })
    }

    @Test fun heardTasksAreTidiedToo() = runTest {
        settings.settings.value = settings.settings.value.copy(tidyOnSave = true)
        val ai = Ai(AiTidy.Success(tidy))
        val (model, _) = model(ai)
        model.onAction(CaptureAction.TasksHeard(listOf(written)))
        runCurrent()
        assertEquals("Ritira il pane", tasks.tasks.value.single().title)
    }

    @Test fun whereTheyDisagreeTheRulesWinUnlessProfileSaysTheAi() = runTest {
        settings.settings.value = settings.settings.value.copy(tidyOnSave = true)
        val ai = Ai(AiTidy.Success(tidy.copy(time = LocalTime.of(19, 0))))
        val (model, messages) = model(ai)
        model.onAction(CaptureAction.TaskWritten(rules, null, written = written))
        runCurrent()
        assertEquals(rules.copy(id = tasks.tasks.value.single().id), tasks.tasks.value.single())
        assertNull(messages.current.value)
        settings.settings.value = settings.settings.value.copy(tidyAiWins = true)
        model.onAction(CaptureAction.TaskWritten(rules, null, written = written))
        runCurrent()
        val tidied = tasks.tasks.value.first()
        assertEquals("Ritira il pane", tidied.title)
        assertEquals("7:00 PM", tidied.time)
    }

    @Test fun notTidiedAgainNorWhenProfileSaysNo() = runTest {
        val ai = Ai(AiTidy.Success(tidy))
        val (model, _) = model(ai)
        model.onAction(CaptureAction.TaskWritten(rules, null, written = written))
        runCurrent()
        settings.settings.value = settings.settings.value.copy(tidyOnSave = true)
        model.onAction(CaptureAction.TaskWritten(rules.copy(title = "Ritira il pane"), null, written = written, tidied = true))
        runCurrent()
        assertTrue(ai.asked.isEmpty())
        assertEquals(listOf("Ritira il pane", "Devo ritirare il pane"), tasks.tasks.value.map { it.title })
    }

    @Test fun aTaskChangedWhileTheAiReadsItStaysAsTheUserLeftIt() = runTest {
        settings.settings.value = settings.settings.value.copy(tidyOnSave = true)
        val ai = Ai(AiTidy.Success(tidy)).apply { gate = CompletableDeferred() }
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
        settings.settings.value = settings.settings.value.copy(tidyOnSave = true)
        val ai = Ai(AiTidy.Offline)
        val (model, messages) = model(ai)
        model.onAction(CaptureAction.TaskWritten(rules, null, written = written))
        runCurrent()
        assertNull(messages.current.value)
        ai.answer = AiTidy.KeyRejected
        model.onAction(CaptureAction.TaskWritten(rules, null, written = written))
        runCurrent()
        assertEquals("Not tidied. " + tidyProblem(AiTidy.KeyRejected), messages.current.value?.text)
        assertEquals(listOf("Devo ritirare il pane", "Devo ritirare il pane"), tasks.tasks.value.map { it.title })
    }

    private object Tidy {
        fun readingOf(task: Task) = me.pallino.logic.tasks.Tidied.readingOf(task)
    }
}
