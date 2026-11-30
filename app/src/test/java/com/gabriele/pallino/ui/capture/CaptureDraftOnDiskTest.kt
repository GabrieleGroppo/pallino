package com.gabriele.pallino.ui.capture

import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModelStore
import com.gabriele.pallino.data.FakeCaptureDraftRepository
import com.gabriele.pallino.data.FakeNoteRepository
import com.gabriele.pallino.data.FakePlaceRepository
import com.gabriele.pallino.data.FakeProjectRepository
import com.gabriele.pallino.data.FakeSettingsRepository
import com.gabriele.pallino.data.FakeSpaceRepository
import com.gabriele.pallino.data.FakeTaskRepository
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.ProjectId
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.TaskId
import com.gabriele.pallino.data.capture.CaptureDraft
import com.gabriele.pallino.data.notes.NoteRepository
import com.gabriele.pallino.data.sid
import com.gabriele.pallino.data.tasks.TaskRepository
import com.gabriele.pallino.logic.ListStyle
import com.gabriele.pallino.ui.notes.ListDraft
import com.gabriele.pallino.ui.common.Messages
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
        val left = CaptureDraft(isNote = true, body = "Words", task = "Also a task", listTitle = "Groceries", bookmarkUrl = "https://x.org", project = ProjectId("p"))
        drafts.draft = left
        val state = model().draft
        assertEquals(left, state.saved())
        // one an earlier version left with a title: it leads the text, which is saved without one
        drafts.draft = left.copy(title = "Title")
        assertEquals(left.copy(body = "# Title\n\nWords"), model().draft.saved())
    }

    @Test fun aListComesBackWithItsItemsAndStyle() = runTest {
        drafts.draft = CaptureDraft(isNote = true, isList = true, list = "- [x] milk\n  - [ ] oat\n- [ ] bread")
        val state = model().draft
        assertEquals("- [x] milk\n  - [ ] oat\n- [ ] bread", state.list.body())
        assertEquals(ListStyle.Checks, state.list.style)
        drafts.draft = CaptureDraft(isNote = true, isList = true, list = "- milk")
        assertEquals(ListStyle.Bullets, model().draft.list.style)
    }

    @Test fun aListWrittenGoesToDiskToo() = runTest {
        val state = model().draft
        state.isNote = true
        state.isList = true
        state.list = ListDraft("- [ ] milk")
        changed()
        advanceTimeBy(301)
        runCurrent()
        assertEquals("- [ ] milk", drafts.draft?.list)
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
