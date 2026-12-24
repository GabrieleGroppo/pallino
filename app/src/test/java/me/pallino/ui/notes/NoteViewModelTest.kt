package me.pallino.ui.notes

import androidx.lifecycle.ViewModelStore
import me.pallino.data.Project
import me.pallino.data.ProjectId
import me.pallino.data.FakeProjectRepository
import me.pallino.data.FakeSettingsRepository
import me.pallino.data.FakeSpaceRepository
import me.pallino.data.FakeTaskRepository
import me.pallino.data.FakeTrashRepository
import me.pallino.data.FakeNoteRepository
import me.pallino.data.Note
import me.pallino.data.NoteId
import me.pallino.data.PERSONAL
import me.pallino.data.Space
import me.pallino.data.UNIVERSITY
import me.pallino.data.notes.NoteRepository
import me.pallino.logic.notes.ExtractNoteTasks
import me.pallino.ui.common.Messages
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
import me.pallino.logic.autoTitle
import org.junit.Assert.assertNull
import org.junit.Assert.assertEquals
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

    /** The notes, and what was asked of them, in order. */
    private class Recorded(val fake: FakeNoteRepository) : NoteRepository by fake {
        val calls = mutableListOf<String>()
        override suspend fun update(note: Note) { calls += "update"; fake.update(note) }
        override suspend fun commit(id: NoteId) { calls += "commit"; fake.commit(id) }
    }

    private fun TestScope.model(
        notes: NoteRepository, tasks: FakeTaskRepository = FakeTaskRepository(), compute: TestDispatcher, settings: FakeSettingsRepository = FakeSettingsRepository(),
        projects: FakeProjectRepository = FakeProjectRepository(), isNew: Boolean = false,
    ): NoteViewModel {
        val model = NoteViewModel(dinner.id, notes, tasks, FakeSpaceRepository(listOf(Space("Personal", id = PERSONAL), Space("University", id = UNIVERSITY))),
            projects, settings, FakeTrashRepository(), Messages(backgroundScope), backgroundScope,
            ExtractNoteTasks(settings, tasks, null, Clock.systemUTC()), compute, isNew = isNew)
        store.put("note", model)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect {} }
        return model
    }

    @Test fun aNewNoteLeftEmptyIsNotKept() = runTest {
        /** What is left of a note opened empty, with [written] in it as the page closes. */
        suspend fun left(isNew: Boolean, written: String?): String? {
            val notes = FakeNoteRepository(listOf(dinner.copy(title = autoTitle(""), body = "")))
            val model = model(notes, compute = StandardTestDispatcher(testScheduler), isNew = isNew)
            runCurrent()
            if (written != null) model.onAction(NoteAction.Edited(written))
            store.clear()
            runCurrent()
            return notes.getNote(dinner.id)?.body
        }
        assertNull(left(isNew = true, written = null))
        // written a moment before leaving, and not saved yet
        assertEquals("Milk", left(isNew = true, written = "Milk"))
        // one there was already is the user's, empty or not
        assertEquals("", left(isNew = false, written = null))
    }

    @Test fun tenKeysInARowAreOneSave() = runTest {
        val notes = Recorded(FakeNoteRepository(listOf(dinner)))
        val model = model(notes, compute = StandardTestDispatcher(testScheduler))
        runCurrent()
        repeat(10) { i ->
            model.onAction(NoteAction.Edited(dinner.body + "x".repeat(i + 1)))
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
        model.onAction(NoteAction.Edited("# Menu\n- risotto #dinner"))
        model.onAction(NoteAction.FinishedEditing); runCurrent()
        assertEquals(listOf("update", "commit"), notes.calls)
        val saved = notes.fake.notes.value.single()
        assertEquals("# Menu\n- risotto #dinner", saved.body)
        // a name given keeps, the #tags written are the note's
        assertEquals("Dinner menu", saved.title)
        assertEquals(listOf("dinner"), saved.tags)
        // nothing left to save after the pause
        advanceTimeBy(SAVE_PAUSE_MS + 1); runCurrent()
        assertEquals(listOf("update", "commit"), notes.calls)
    }

    @Test fun aNameTakenFromTheTextFollowsIt() = runTest {
        val fresh = dinner.copy(title = "Shopping", body = "# Shopping\n- milk")
        val notes = FakeNoteRepository(listOf(fresh))
        val model = model(notes, compute = StandardTestDispatcher(testScheduler))
        runCurrent()
        model.onAction(NoteAction.Edited("# Groceries\n- milk"))
        model.onAction(NoteAction.SaveNow); runCurrent()
        assertEquals("Groceries", notes.notes.value.single().title)
    }

    @Test fun archivingRightAfterWritingKeepsTheText() = runTest {
        val notes = FakeNoteRepository(listOf(dinner))
        val model = model(notes, compute = StandardTestDispatcher(testScheduler))
        runCurrent()
        model.onAction(NoteAction.Edited("New text"))
        model.onAction(NoteAction.Archive(true)); runCurrent()
        val saved = notes.notes.value.single()
        assertEquals("New text", saved.body)
        assertTrue(saved.archived)
    }

    @Test fun goingOutOfSightSavesAtOnce() = runTest {
        val notes = FakeNoteRepository(listOf(dinner))
        val model = model(notes, compute = StandardTestDispatcher(testScheduler))
        runCurrent()
        model.onAction(NoteAction.Edited("Written before the screen went off"))
        model.onAction(NoteAction.SaveNow); runCurrent()
        assertEquals("Written before the screen went off", notes.notes.value.single().body)
    }

    @Test fun closingThePageSavesTheDraft() = runTest {
        val notes = FakeNoteRepository(listOf(dinner))
        val model = model(notes, compute = StandardTestDispatcher(testScheduler))
        runCurrent()
        model.onAction(NoteAction.Edited("Written right before Back"))
        store.clear(); runCurrent()
        assertEquals("Written right before Back", notes.notes.value.single().body)
    }

    @Test fun selectedLinesStayIntactAndLinkedTasksFollowTheNote() = runTest {
        val tasks = FakeTaskRepository()
        val notes = FakeNoteRepository(listOf(dinner.copy(projectId = party.id)))
        val model = model(notes, tasks, StandardTestDispatcher(testScheduler), projects = FakeProjectRepository(listOf(party)))
        runCurrent()
        val text = "Menu #summer\n- [ ] book the caterer\n- [x] dessert"
        model.onAction(NoteAction.Edited(text))
        model.makeTasks(text, 1, 2)
        model.makeTasks("# Menu", 0, 0)
        runCurrent()
        val all = model.uiState.value.linkedTasks
        assertEquals(listOf("Book the caterer", "Dessert"), all.map { it.title })
        assertEquals(listOf(false, true), all.map { it.done })
        assertTrue(all.all { it.noteId == dinner.id && it.space == PERSONAL && it.projectId == party.id && "summer" in it.tags })
        assertEquals("- [ ] book the caterer", all.first().source)
        assertTrue(model.addLinkedTask("order flowers"))
        model.onAction(NoteAction.DetachTask(all.first().id))
        runCurrent()
        assertEquals(listOf("Order flowers", "Dessert"), model.uiState.value.linkedTasks.map { it.title })
        assertEquals(null, tasks.getTask(all.first().id)!!.noteId)
        assertEquals(text, notes.getNote(dinner.id)!!.body)
    }

    private val party = Project(ProjectId("party"), PERSONAL, "Party")
    private val house = Project(ProjectId("house"), PERSONAL, "New house")

    @Test fun aNoteIsInOneProjectOrMoreAndItsTextStaysAsItIs() = runTest {
        val notes = FakeNoteRepository(listOf(dinner))
        val model = model(notes, compute = StandardTestDispatcher(testScheduler), projects = FakeProjectRepository(listOf(party, house)))
        fun on(a: NoteAction) { model.onAction(a); runCurrent() }
        fun inside() = model.uiState.value.inProjects.map { it.name }
        runCurrent()
        on(NoteAction.ProjectToggled(party.id))
        on(NoteAction.ProjectToggled(house.id))
        assertEquals(listOf("Party", "New house"), inside())
        assertEquals(party.id to listOf("New-house"), notes.notes.value.single().let { it.projectId to it.tags })
        // neither shown nor written in the text, which goes on being saved without it
        assertEquals(dinner.body, model.uiState.value.shown!!.body)
        on(NoteAction.Edited("- a cake"))
        on(NoteAction.FinishedEditing)
        assertEquals("- a cake" to listOf("Party", "New house"), notes.notes.value.single().body to inside())
        // the first taken off, the other one takes its place
        on(NoteAction.ProjectToggled(party.id))
        assertEquals(house.id to emptyList<String>(), notes.notes.value.single().let { it.projectId to it.tags })
        on(NoteAction.ProjectToggled(house.id))
        assertEquals(emptyList<String>(), inside())
        // a new one, by its name
        on(NoteAction.ProjectNamed("Garden"))
        assertEquals(listOf("Garden"), inside())
    }
}
