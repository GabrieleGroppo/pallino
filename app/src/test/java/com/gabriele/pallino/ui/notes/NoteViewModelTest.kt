package com.gabriele.pallino.ui.notes

import androidx.lifecycle.ViewModelStore
import com.gabriele.pallino.data.FakePlaceRepository
import com.gabriele.pallino.data.FakeProjectRepository
import com.gabriele.pallino.data.FakeSettingsRepository
import com.gabriele.pallino.data.FakeSpaceRepository
import com.gabriele.pallino.data.FakeTaskRepository
import com.gabriele.pallino.data.FakeTrashRepository
import com.gabriele.pallino.data.FakeNoteRepository
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.NoteType
import com.gabriele.pallino.data.PERSONAL
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.TaskId
import com.gabriele.pallino.data.UNIVERSITY
import com.gabriele.pallino.data.notes.NoteRepository
import com.gabriele.pallino.logic.notes.ExtractNoteTasks
import com.gabriele.pallino.ui.common.Messages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock

/** A note's page: what it shows besides the note, and what is worked out off the main thread. */
@OptIn(ExperimentalCoroutinesApi::class)
class NoteViewModelTest {
    private val store = ViewModelStore()
    @Before fun setup() { Dispatchers.setMain(StandardTestDispatcher()) }
    @After fun cleanup() { store.clear(); Dispatchers.resetMain() }

    private val dinner = Note(NoteId("dinner"), PERSONAL, "Dinner menu", "- vegetarian main\n- dessert tiramisù\n- caterer tasting")
    private val ideas = Note(NoteId("ideas"), PERSONAL, "Dinner menu ideas", "- vegetarian main\n- dessert tiramisù")
    private val elsewhere = ideas.copy(id = NoteId("elsewhere"), space = UNIVERSITY)
    private val passport = Note(NoteId("passport"), PERSONAL, "Passport", "Book the slot online")
    private val template = Note(NoteId("template"), UNIVERSITY, "Weekly review", "## Done\n\n## Next", type = NoteType.Template)

    /** The notes, and what was asked of them, in order. */
    private class Recorded(val fake: FakeNoteRepository) : NoteRepository by fake {
        val calls = mutableListOf<String>()
        override suspend fun update(note: Note) { calls += "update"; fake.update(note) }
        override suspend fun commit(id: NoteId) { calls += "commit"; fake.commit(id) }
    }

    private fun TestScope.model(notes: NoteRepository, tasks: FakeTaskRepository = FakeTaskRepository(), compute: TestDispatcher): NoteViewModel {
        val settings = FakeSettingsRepository()
        val model = NoteViewModel(dinner.id, notes, tasks, FakeSpaceRepository(listOf(Space("Personal", id = PERSONAL), Space("University", id = UNIVERSITY))),
            FakeProjectRepository(), FakePlaceRepository(), settings, FakeTrashRepository(), Messages(backgroundScope), backgroundScope,
            ExtractNoteTasks(settings, tasks, null, Clock.systemUTC()), compute)
        store.put("note", model)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect {} }
        return model
    }

    @Test fun theNoteComesFirstAndTheSimilarOnesAfterOffTheMainThread() = runTest {
        val model = model(FakeNoteRepository(listOf(dinner, ideas, elsewhere, passport, template)), compute = StandardTestDispatcher(testScheduler))
        runCurrent()
        val state = model.uiState.value
        assertEquals(dinner, state.note)
        assertEquals(listOf("ideas"), state.similar.map { it.first.id.value })
        // only templates, of every space
        assertEquals(listOf(template), state.templates)
    }

    @Test fun theSimilarNotesAreLookedForAgainWhenTheMenuOpens() = runTest {
        val notes = FakeNoteRepository(listOf(dinner, ideas, passport))
        val model = model(notes, compute = StandardTestDispatcher(testScheduler))
        runCurrent()
        assertEquals(listOf("ideas"), model.uiState.value.similar.map { it.first.id.value })
        notes.notes.value = notes.notes.value.map { if (it.id == ideas.id) it.copy(title = "Taxes", body = "Something else entirely") else it }
        // looked for again when the menu with Merge opens
        model.onAction(NoteAction.LookForSimilar)
        runCurrent()
        assertTrue(model.uiState.value.similar.isEmpty())
    }

    @Test fun theNoteAsAPallinoFileIsMadeWhenItIsExported() = runTest {
        val tasks = FakeTaskRepository(listOf(Task(TaskId("t"), PERSONAL, "Book the caterer", noteId = dinner.id)))
        val model = model(FakeNoteRepository(listOf(dinner)), tasks, StandardTestDispatcher(testScheduler))
        runCurrent()
        val file = model.pallino()!!
        assertTrue(file, "Book the caterer" in file)
        assertTrue(file, "vegetarian main" in file)
    }

    @Test fun tenKeysInARowAreOneSave() = runTest {
        val notes = Recorded(FakeNoteRepository(listOf(dinner)))
        val model = model(notes, compute = StandardTestDispatcher(testScheduler))
        runCurrent()
        repeat(10) { i ->
            model.onAction(NoteAction.Edited("Dinner menu", dinner.body + "x".repeat(i + 1)))
            advanceTimeBy(50); runCurrent()
        }
        assertTrue(notes.calls.isEmpty())
        advanceTimeBy(SAVE_PAUSE_MS); runCurrent()
        assertEquals(listOf("update"), notes.calls)
        assertEquals(dinner.body + "xxxxxxxxxx", notes.fake.notes.value.single().body)
    }

    @Test fun finishingSavesWhatIsWrittenBeforeSettlingTheNote() = runTest {
        val notes = Recorded(FakeNoteRepository(listOf(dinner)))
        val model = model(notes, compute = StandardTestDispatcher(testScheduler))
        runCurrent()
        model.onAction(NoteAction.Edited("", "# Menu\n- risotto #dinner"))
        model.onAction(NoteAction.FinishedEditing); runCurrent()
        assertEquals(listOf("update", "commit"), notes.calls)
        val saved = notes.fake.notes.value.single()
        assertEquals("# Menu\n- risotto #dinner", saved.body)
        // a title left empty is taken from the text, the #tags written are the note's
        assertEquals("Menu", saved.title)
        assertEquals(listOf("dinner"), saved.tags)
        // and the emptied title field shows it, from the saved text
        assertEquals("Menu", model.uiState.value.titleFromText)
        // nothing left to save after the pause
        advanceTimeBy(SAVE_PAUSE_MS + 1); runCurrent()
        assertEquals(listOf("update", "commit"), notes.calls)
    }

    @Test fun pinningRightAfterWritingKeepsTheText() = runTest {
        val notes = FakeNoteRepository(listOf(dinner))
        val model = model(notes, compute = StandardTestDispatcher(testScheduler))
        runCurrent()
        model.onAction(NoteAction.Edited("Dinner menu", "New text"))
        model.onAction(NoteAction.TogglePin); runCurrent()
        val saved = notes.notes.value.single()
        assertEquals("New text", saved.body)
        assertTrue(saved.pinned)
    }

    @Test fun goingOutOfSightSavesAtOnce() = runTest {
        val notes = FakeNoteRepository(listOf(dinner))
        val model = model(notes, compute = StandardTestDispatcher(testScheduler))
        runCurrent()
        model.onAction(NoteAction.Edited("Dinner menu", "Written before the screen went off"))
        model.onAction(NoteAction.SaveNow); runCurrent()
        assertEquals("Written before the screen went off", notes.notes.value.single().body)
    }

    @Test fun closingThePageSavesTheDraft() = runTest {
        val notes = FakeNoteRepository(listOf(dinner))
        val model = model(notes, compute = StandardTestDispatcher(testScheduler))
        runCurrent()
        model.onAction(NoteAction.Edited("Dinner menu", "Written right before Back"))
        store.clear(); runCurrent()
        assertEquals("Written right before Back", notes.notes.value.single().body)
        assertFalse(notes.notes.value.single().pinned)
    }
}
