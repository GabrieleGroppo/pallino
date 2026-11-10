package com.gabriele.pallino.ui.notes

import androidx.lifecycle.ViewModelStore
import com.gabriele.pallino.data.*
import com.gabriele.pallino.data.ai.*
import com.gabriele.pallino.data.settings.AppSettings
import com.gabriele.pallino.logic.notes.ExtractNoteTasks
import com.gabriele.pallino.ui.common.Messages
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NoteExtractionTest {
    private val store = ViewModelStore()
    @Before fun setup() { Dispatchers.setMain(StandardTestDispatcher()) }
    @After fun cleanup() { store.clear(); Dispatchers.resetMain() }
    private val note = Note(NoteId("note"), PERSONAL, "Test", "- [ ] Call Luca\n  - [ ] Ask about report")

    private fun TestScope.model(
        notes: FakeNoteRepository, tasks: FakeTaskRepository, settings: FakeSettingsRepository, provider: AiProvider? = null,
        messages: Messages = Messages(backgroundScope),
    ): NoteViewModel {
        val model = NoteViewModel(note.id, notes, tasks, FakeSpaceRepository(listOf(Space("Personal", id = PERSONAL))),
            FakeProjectRepository(), FakePlaceRepository(), settings, FakeTrashRepository(), messages, backgroundScope,
            ExtractNoteTasks(settings, tasks, provider, Clock.systemUTC()), StandardTestDispatcher(testScheduler))
        store.put("note", model)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect {} }
        runCurrent()
        return model
    }

    @Test fun reviewEditsAreSavedOnlyOnConfirmationAndNoteIsPreserved() = runTest {
        val notes = FakeNoteRepository(listOf(note)); val tasks = FakeTaskRepository()
        val model = model(notes, tasks, FakeSettingsRepository())
        model.onAction(NoteAction.ExtractTasks); runCurrent()
        assertEquals(2, model.uiState.value.candidates!!.size)
        assertTrue(tasks.tasks.value.isEmpty())
        val first = model.uiState.value.candidates!!.first()
        model.onAction(NoteAction.ProposalEdited(0, first.copy(task = first.task.copy(title = "Phone Luca", day = LocalDate.of(2026, 11, 4), deadline = LocalDate.of(2026, 11, 5)))))
        model.onAction(NoteAction.CreateTasks(listOf(0))); runCurrent()
        val saved = tasks.tasks.value.single()
        assertEquals("Phone Luca", saved.title)
        assertEquals(LocalDate.of(2026, 11, 4), saved.day)
        assertEquals(LocalDate.of(2026, 11, 5), saved.deadline)
        assertEquals(note, notes.notes.value.single())
    }

    @Test fun aProposalUnderAnExistingTaskCanLeaveItButNotPickAnother() = runTest {
        val call = Task(TaskId.new(), note.space, "Call Luca", noteId = note.id)
        val notes = FakeNoteRepository(listOf(note)); val tasks = FakeTaskRepository(listOf(call))
        val model = model(notes, tasks, FakeSettingsRepository())
        model.onAction(NoteAction.ExtractTasks); runCurrent()
        val ask = model.uiState.value.candidates!!.single()
        assertEquals(call, ask.under)
        model.onAction(NoteAction.ProposalEdited(0, ask.copy(under = call.copy(id = TaskId.new())))); runCurrent()
        assertEquals(call, model.uiState.value.candidates!!.single().under)
        model.onAction(NoteAction.ProposalEdited(0, ask.copy(under = null))); runCurrent()
        assertFalse(model.uiState.value.candidates!!.single().isSubtask)
    }

    @Test fun aTaskWhoseLineChangedIsUpdatedOnConfirmationAndStaysAChange() = runTest {
        val call = Task(TaskId.new(), note.space, "Call Luca", time = "8:00 AM", noteId = note.id, source = "- [ ] Call Luca at 8am")
        val notes = FakeNoteRepository(listOf(note.copy(body = "- [ ] Call Luca at 9am"))); val tasks = FakeTaskRepository(listOf(call))
        val messages = Messages(backgroundScope)
        val model = model(notes, tasks, FakeSettingsRepository(), messages = messages)
        model.onAction(NoteAction.ExtractTasks); runCurrent()
        val change = model.uiState.value.candidates!!.single()
        assertEquals(call, change.replaces)
        // it can't become a new task
        model.onAction(NoteAction.ProposalEdited(0, change.copy(replaces = null))); runCurrent()
        assertEquals(call, model.uiState.value.candidates!!.single().replaces)
        model.onAction(NoteAction.CreateTasks(listOf(0))); runCurrent()
        assertEquals(listOf(call.copy(time = "9:00 AM", source = "- [ ] Call Luca at 9am")), tasks.tasks.value)
        assertEquals("1 task updated", messages.current.value?.text)
    }

    @Test fun changedNoteDisablesSavingAndRequiresReextraction() = runTest {
        val notes = FakeNoteRepository(listOf(note)); val tasks = FakeTaskRepository()
        val model = model(notes, tasks, FakeSettingsRepository())
        model.onAction(NoteAction.ExtractTasks); runCurrent()
        notes.update(note.copy(body = "New text")); runCurrent()
        assertTrue(model.uiState.value.extractionStale)
        model.onAction(NoteAction.CreateTasks(listOf(0))); runCurrent()
        assertTrue(tasks.tasks.value.isEmpty())
        model.onAction(NoteAction.ExtractTasks); runCurrent()
        assertFalse(model.uiState.value.extractionStale)
        assertTrue(model.uiState.value.candidates!!.isEmpty())
    }

    @Test fun dismissalCancelsInferenceWithoutSavingAndRetryWorks() = runTest {
        var cancelled = false
        val provider = object : AiProvider {
            override suspend fun extractTasks(engine: AiEngine, request: TaskExtractionRequest): AiExtraction {
                try { awaitCancellation() } finally { cancelled = true }
            }
        }
        val settings = FakeSettingsRepository().apply { this.settings.value = AppSettings(extractionMode = ExtractionMode.Ai) }
        val tasks = FakeTaskRepository()
        val model = model(FakeNoteRepository(listOf(note)), tasks, settings, provider)
        model.onAction(NoteAction.ExtractTasks); runCurrent()
        assertTrue(model.uiState.value.extracting)
        model.dismissExtraction(); runCurrent()
        assertTrue(cancelled)
        assertFalse(model.uiState.value.extracting)
        assertTrue(tasks.tasks.value.isEmpty())
        model.onAction(NoteAction.ExtractWithRules); runCurrent()
        assertEquals(2, model.uiState.value.candidates!!.size)
    }

    @Test fun whileTheCloudReadsTheNoteTheStateSaysSo() = runTest {
        val provider = object : AiProvider {
            override suspend fun extractTasks(engine: AiEngine, request: TaskExtractionRequest): AiExtraction = awaitCancellation()
        }
        val settings = FakeSettingsRepository().apply {
            this.settings.value = AppSettings(extractionMode = ExtractionMode.Ai, cloudAiSteps = setOf(AiStep.TaskExtraction))
        }
        val model = model(FakeNoteRepository(listOf(note)), FakeTaskRepository(), settings, provider)
        model.onAction(NoteAction.ExtractTasks); runCurrent()
        assertTrue(model.uiState.value.extracting)
        assertTrue(model.uiState.value.extractingInCloud)
        model.dismissExtraction(); runCurrent()
        assertFalse(model.uiState.value.extractingInCloud)
        // on the phone, or with the rules, it isn't the cloud
        settings.settings.value = settings.settings.value.copy(cloudAiSteps = emptySet())
        model.onAction(NoteAction.ExtractTasks); runCurrent()
        assertTrue(model.uiState.value.extracting)
        assertFalse(model.uiState.value.extractingInCloud)
        model.dismissExtraction(); runCurrent()
    }

    @Test fun missingModelIsRecoverableWithExplicitRules() = runTest {
        val settings = FakeSettingsRepository().apply { this.settings.value = AppSettings(extractionMode = ExtractionMode.Ai) }
        val model = model(FakeNoteRepository(listOf(note)), FakeTaskRepository(), settings)
        model.onAction(NoteAction.ExtractTasks); runCurrent()
        assertEquals(AiExtraction.Unavailable, model.uiState.value.extractionProblem)
        assertNull(model.uiState.value.candidates)
        model.onAction(NoteAction.ExtractWithRules); runCurrent()
        assertNull(model.uiState.value.extractionProblem)
        assertEquals(2, model.uiState.value.candidates!!.size)
    }
}
