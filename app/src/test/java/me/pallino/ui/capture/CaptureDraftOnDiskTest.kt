package me.pallino.ui.capture

import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModelStore
import me.pallino.data.FakeCaptureDraftRepository
import me.pallino.data.FakeNoteRepository
import me.pallino.data.FakePlaceRepository
import me.pallino.data.FakeProjectRepository
import me.pallino.data.FakeSettingsRepository
import me.pallino.data.FakeSpaceRepository
import me.pallino.data.FakeTaskRepository
import me.pallino.data.Note
import me.pallino.data.NoteId
import me.pallino.data.ProjectId
import me.pallino.data.Space
import me.pallino.data.Task
import me.pallino.data.TaskId
import me.pallino.data.capture.CaptureDraft
import me.pallino.data.notes.NoteRepository
import me.pallino.data.sid
import me.pallino.data.tasks.TaskRepository
import me.pallino.logic.ListStyle
import me.pallino.ui.notes.ListDraft
import me.pallino.ui.common.Messages
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CaptureDraftOnDiskTest {
    private val drafts = FakeCaptureDraftRepository()
    private val settings = FakeSettingsRepository().apply { named("Ada") }
    private val models = ViewModelStore()

    private var made = 0

    private fun FakeSettingsRepository.named(name: String) {
        settings.value = settings.value.copy(firstName = name)
    }

    @Before fun setMain() { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    @After fun cleanUp() { models.clear(); Dispatchers.resetMain() }

    private fun TestScope.model(notes: NoteRepository = FakeNoteRepository(), tasks: TaskRepository = FakeTaskRepository()): CaptureViewModel = CaptureViewModel(
        tasks, notes, FakeSpaceRepository(listOf(Space("Uni", 0, id = sid(0)))), FakeProjectRepository(),
        FakePlaceRepository(), settings, Messages(backgroundScope), drafts = drafts,
    ).also { models.put("capture${++made}", it) }

    /** Compose's own job, in the app: without it no one hears of a change. */
    private fun TestScope.changed() {
        Snapshot.sendApplyNotifications()
        runCurrent()
    }

    @Test fun whatIsWrittenGoesToDiskAfterAMoment() = runTest {
        val state = model().draft
        state.text = TextFieldValue("A task")
        changed()
        advanceTimeBy(299)
        runCurrent()
        assertNull(drafts.draft)
        advanceTimeBy(2)
        runCurrent()
        assertEquals("A task", drafts.draft?.task)
    }

    @Test fun writingOnPutsItOffAndOnlyTheLastGoes() = runTest {
        val state = model().draft
        listOf("A", "A t", "A task").forEach {
            state.text = TextFieldValue(it)
            changed()
            advanceTimeBy(200)
            runCurrent()
        }
        assertEquals(0, drafts.writes)
        advanceTimeBy(101)
        runCurrent()
        assertEquals("A task" to 1, drafts.draft?.task to drafts.writes)
    }

    /** Or a note saved, the app closed at once, would come back as a draft to save again. */
    @Test fun emptiedItGoesFromDiskAtOnce() = runTest {
        drafts.draft = CaptureDraft(isNote = true, body = "Words")
        val state = model().draft
        state.emptied()
        changed()
        assertNull(drafts.draft)
    }

    /** The app can be closed while a note is going to the database: the draft goes only once it is there. */
    @Test fun aNoteBeingSavedKeepsItsDraftUntilItIsThere() = runTest {
        val saved = CompletableDeferred<Unit>()
        val fake = FakeNoteRepository()
        val model = model(notes = object : NoteRepository by fake {
            override suspend fun add(note: Note): Note {
                saved.await()
                return fake.add(note)
            }
        })
        val state = model.draft
        state.isNote = true
        state.body = TextFieldValue("Words")
        changed()
        advanceTimeBy(301)
        runCurrent()
        model.onAction(CaptureAction.NoteWritten(Note(NoteId.new(), sid(0), "Title", "Words")))
        state.emptied()
        changed()
        assertEquals("Words", drafts.draft?.body)
        saved.complete(Unit)
        runCurrent()
        assertNull(drafts.draft)
        assertEquals(1, fake.notes.value.size)
    }

    @Test fun aTaskBeingSavedKeepsItsDraftUntilItIsThere() = runTest {
        val saved = CompletableDeferred<Unit>()
        val fake = FakeTaskRepository()
        val model = model(tasks = object : TaskRepository by fake {
            override suspend fun add(task: Task): Task {
                saved.await()
                return fake.add(task)
            }
        })
        val state = model.draft
        state.text = TextFieldValue("A task")
        changed()
        advanceTimeBy(301)
        runCurrent()
        model.onAction(CaptureAction.TaskWritten(Task(TaskId("t"), sid(0), "A task"), null))
        state.emptied()
        changed()
        assertEquals("A task", drafts.draft?.task)
        saved.complete(Unit)
        runCurrent()
        assertNull(drafts.draft)
    }

    @Test fun wordsWrittenAfterSavingStayWhenTheSaveEnds() = runTest {
        val saved = CompletableDeferred<Unit>()
        val fake = FakeNoteRepository()
        val model = model(notes = object : NoteRepository by fake {
            override suspend fun add(note: Note): Note {
                saved.await()
                return fake.add(note)
            }
        })
        val state = model.draft
        state.body = TextFieldValue("First")
        changed()
        advanceTimeBy(301)
        runCurrent()
        model.onAction(CaptureAction.NoteWritten(Note(NoteId.new(), sid(0), "Title", "First")))
        state.emptied()
        changed()
        state.body = TextFieldValue("Second")
        changed()
        advanceTimeBy(301)
        saved.complete(Unit)
        runCurrent()
        assertEquals("Second", drafts.draft?.body)
    }

    @Test fun emptiedItDoesntComeBackFromAWritePending() = runTest {
        val state = model().draft
        state.text = TextFieldValue("A task")
        changed()
        advanceTimeBy(100)
        state.emptied()
        changed()
        advanceTimeBy(1000)
        runCurrent()
        assertNull(drafts.draft)
    }

    @Test fun addOpensAsItWasLeft() = runTest {
        val left = CaptureDraft(isNote = true, body = "Words", task = "Also a task", bookmarkUrl = "https://x.org", project = ProjectId("p"))
        drafts.draft = left
        val state = model().draft
        assertEquals(left, state.saved())
        // one an earlier version left with a title: it leads the text, which is saved without one
        drafts.draft = left.copy(title = "Title")
        assertEquals(left.copy(body = "# Title\n\nWords"), model().draft.saved())
    }

    @Test fun aListLeftWhenAddHadListsComesBackAsANote() = runTest {
        drafts.draft = CaptureDraft(isNote = true, isList = true, listTitle = "Shop", list = "- [x] milk\n  - [ ] oat\n- [ ] bread")
        val state = model().draft
        assertEquals(true to "# Shop\n\n- [x] milk\n  - [ ] oat\n- [ ] bread", state.isNote to state.body.text)
        assertEquals(CaptureDraft(isNote = true, body = "# Shop\n\n- [x] milk\n  - [ ] oat\n- [ ] bread"), state.saved())
    }

    @Test fun wordsWrittenWhileItIsReadWin() = runTest {
        drafts.draft = CaptureDraft(task = "Old words")
        drafts.ready = CompletableDeferred()
        val state = model().draft
        state.text = TextFieldValue("New words")
        drafts.ready!!.complete(Unit)
        changed()
        assertEquals("New words", state.text.text)
    }

    @Test fun modeAloneIsNoDraft() = runTest {
        val state = model().draft
        state.isNote = true
        state.projectId = ProjectId("p")
        changed()
        advanceTimeBy(1000)
        runCurrent()
        assertEquals(0, drafts.writes)
    }

    @Test fun withoutAUserThereIsNoDraftToFind() = runTest {
        settings.named("")
        drafts.draft = CaptureDraft(task = "From before Erase data")
        assertEquals("", model().draft.text.text)
        runCurrent()
        assertNull(drafts.draft)
    }

    @Test fun whatTheMicrophoneIsHearingIsntSaved() = runTest {
        val state = model().draft
        state.listening = true
        state.heard = "half a sentence"
        changed()
        advanceTimeBy(1000)
        runCurrent()
        assertEquals(0, drafts.writes)
    }
}
