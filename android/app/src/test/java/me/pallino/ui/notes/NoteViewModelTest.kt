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
import me.pallino.logic.notes.mergeText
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
        override suspend fun update(note: Note, from: Note?): Note? { calls += "update"; return fake.update(note, from) }
        override suspend fun commit(id: NoteId) { calls += "commit"; fake.commit(id) }
    }

    private fun TestScope.model(
        notes: NoteRepository, tasks: FakeTaskRepository = FakeTaskRepository(), compute: TestDispatcher, settings: FakeSettingsRepository = FakeSettingsRepository(),
        projects: FakeProjectRepository = FakeProjectRepository(), isNew: Boolean = false, key: String = "note", messages: Messages = Messages(backgroundScope),
    ): NoteViewModel {
        val model = NoteViewModel(dinner.id, notes, tasks, FakeSpaceRepository(listOf(Space("Personal", id = PERSONAL), Space("University", id = UNIVERSITY))),
            projects, settings, FakeTrashRepository(), messages, backgroundScope,
            ExtractNoteTasks(settings, tasks, null, Clock.systemUTC()), compute, isNew = isNew)
        store.put(key, model)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect {} }
        return model
    }

    /** What the page does with a change made elsewhere: it takes it in, and says so with its next text. */
    private class Page(private val model: NoteViewModel, var text: String) {
        var seen = 0
        init { model.onAction(NoteAction.WritingStarted(text, text)) }
        fun type(change: (String) -> String) { text = change(text); model.onAction(NoteAction.Edited(text, seen)) }
        fun takeIn() {
            val late = model.uiState.value.joined.filter { it.nth > seen }.ifEmpty { return }
            seen = late.last().nth
            type { late.takenIn(it) }
        }
    }

    @Test fun aNoteChangedElsewhereWhileItIsWrittenKeepsBoth() = runTest {
        val notes = FakeNoteRepository(listOf(dinner))
        val model = model(notes, compute = StandardTestDispatcher(testScheduler))
        runCurrent()
        val page = Page(model, dinner.body)
        page.type { "$it!" }
        // the sync changes the first line before the page has saved
        notes.update(dinner.copy(body = dinner.body.replace("main", "main course")))
        runCurrent()
        // a key typed before the page took it in
        page.type { "$it?" }
        advanceTimeBy(SAVE_PAUSE_MS + 1)
        runCurrent()
        val both = "- vegetarian main course\n- dessert tiramisù\n- caterer tasting!?"
        assertEquals(both, notes.getNote(dinner.id)?.body)
        page.takeIn()
        assertEquals(both, page.text)
        // and with nothing written, the page follows
        advanceTimeBy(SAVE_PAUSE_MS + 1)
        runCurrent()
        notes.update(notes.getNote(dinner.id)!!.copy(body = "$both\n- wine"))
        runCurrent()
        page.takeIn()
        assertEquals("$both\n- wine", page.text)
        advanceTimeBy(SAVE_PAUSE_MS + 1)
        runCurrent()
        assertEquals("$both\n- wine", notes.getNote(dinner.id)?.body)
    }

    @Test fun changesThatComeOneAfterTheOtherAsKeysAreTypedAreInOnceAndSoAreTheKeys() = runTest {
        val notes = FakeNoteRepository(listOf(dinner))
        val model = model(notes, compute = StandardTestDispatcher(testScheduler))
        runCurrent()
        val page = Page(model, dinner.body)
        fun elsewhere(change: (String) -> String) = backgroundScope.launch { val n = notes.getNote(dinner.id)!!; notes.update(n.copy(body = change(n.body)), n) }
        for (key in '0'..'9') {
            // typed over the key of before, which isn't to come back with the change
            page.type { it.dropLastWhile(Char::isDigit) + key }
            // each on the last line too, the one being written
            elsewhere { it.replace("main", "main $key").replace(" caterer", " $key caterer") }
            runCurrent()
            if (key == '6') page.takeIn()
        }
        val lines = "- vegetarian main 9 8 7 6 5 4 3 2 1 0\n- dessert tiramisù\n- 0 1 2 3 4 5 6 7 8 9 caterer tasting9"
        page.takeIn()
        assertEquals(lines, page.text)
        advanceTimeBy(SAVE_PAUSE_MS + 1)
        runCurrent()
        assertEquals(lines, notes.getNote(dinner.id)?.body)
    }

    @Test fun thePagesOwnSavesAndTheRoomAroundTheTextChangeNothingInIt() = runTest {
        val notes = FakeNoteRepository(listOf(dinner))
        val model = model(notes, compute = StandardTestDispatcher(testScheduler))
        runCurrent()
        val page = Page(model, dinner.body)
        repeat(5) {
            page.type { "$it x " }
            advanceTimeBy(SAVE_PAUSE_MS + 1)
            runCurrent()
        }
        notes.update(notes.getNote(dinner.id)!!.let { it.copy(body = it.body.trim()) })
        runCurrent()
        assertEquals(emptyList<JoinedText>(), model.uiState.value.joined)
        page.type { "$it y" }
        advanceTimeBy(SAVE_PAUSE_MS + 1)
        runCurrent()
        assertEquals(page.text, notes.getNote(dinner.id)?.body)
    }

    @Test fun lockedAndOpenedAgainBeforeASaveLosesNoKey() = runTest {
        val notes = FakeNoteRepository(listOf(dinner))
        val model = model(notes, compute = StandardTestDispatcher(testScheduler))
        runCurrent()
        Page(model, dinner.body).type { "$it and coffee" }
        // the page starts from the note as it still sees it
        val again = Page(model, dinner.body)
        runCurrent()
        again.takeIn()
        assertEquals("${dinner.body} and coffee", again.text)
        advanceTimeBy(SAVE_PAUSE_MS + 1)
        runCurrent()
        assertEquals("${dinner.body} and coffee", notes.getNote(dinner.id)?.body)
    }

    /** Two pages of the same note, a key at a time in turns: no key of either is lost. */
    @Test fun writtenOnTwoPagesInTheSameMomentNoKeyIsLost() = runTest {
        val notes = FakeNoteRepository(listOf(dinner.copy(body = "A:\n\nmiddle\n\nB:")))
        val compute = StandardTestDispatcher(testScheduler)
        val models = List(2) { i -> model(notes, compute = compute, key = "note$i") }
        runCurrent()
        val pages = models.map { Page(it, "A:\n\nmiddle\n\nB:") }
        val pick = java.util.Random(7)
        repeat(60) { n ->
            val key = 'a' + n % 26
            if (n % 2 == 0) pages[0].type { it.replace("\n\nmiddle", "$key\n\nmiddle") } else pages[1].type { "$it$key" }
            advanceTimeBy(pick.nextInt(400).toLong())
            runCurrent()
            pages.forEach(Page::takeIn)
        }
        repeat(4) { advanceTimeBy(SAVE_PAUSE_MS + 1); runCurrent(); pages.forEach(Page::takeIn) }
        val odd = (0 until 60 step 2).map { 'a' + it % 26 }.joinToString("")
        val even = (1 until 60 step 2).map { 'a' + it % 26 }.joinToString("")
        val whole = "A:$odd\n\nmiddle\n\nB:$even"
        assertEquals(whole, notes.getNote(dinner.id)?.body)
        assertEquals(listOf(whole, whole), pages.map { it.text })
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

    @Test fun aNoteIsInOneProjectAtATimeAndItsTextStaysAsItIs() = runTest {
        // put in two by an earlier version: the first is its project
        val notes = FakeNoteRepository(listOf(dinner.copy(projectId = party.id, tags = listOf("New-house"))))
        val model = model(notes, compute = StandardTestDispatcher(testScheduler), projects = FakeProjectRepository(listOf(party, house)))
        fun on(a: NoteAction) { model.onAction(a); runCurrent() }
        fun inside() = model.uiState.value.project?.name
        fun saved() = notes.notes.value.single().let { it.projectId to it.tags }
        runCurrent()
        assertEquals("Party", inside())
        // the other is neither shown nor written in the text, which goes on being saved without it
        assertEquals(dinner.body, model.uiState.value.shown!!.body)
        on(NoteAction.Edited("- a cake"))
        on(NoteAction.ProjectPicked(house.id))
        assertEquals("New house" to (house.id to emptyList<String>()), inside() to saved())
        assertEquals("- a cake", notes.notes.value.single().body)
        on(NoteAction.ProjectPicked(party.id))
        assertEquals("Party" to (party.id to emptyList<String>()), inside() to saved())
        on(NoteAction.ProjectPicked(null))
        assertEquals(null to (null to emptyList<String>()), inside() to saved())
        // a new one, by its name
        on(NoteAction.ProjectNamed("Garden"))
        assertEquals("Garden", inside())
    }

    @Test fun aNoteGoesToAnotherSpaceAndUndoBringsItBackInItsProject() = runTest {
        val notes = FakeNoteRepository(listOf(dinner.copy(projectId = party.id)))
        val messages = Messages(backgroundScope)
        val model = model(notes, compute = StandardTestDispatcher(testScheduler), projects = FakeProjectRepository(listOf(party)), messages = messages)
        runCurrent()
        assertEquals(listOf("Personal", "University"), model.uiState.value.spaces.map { it.name })
        model.onAction(NoteAction.Edited("- a cake"))
        model.onAction(NoteAction.SpacePicked(UNIVERSITY))
        runCurrent()
        // what was being written is in it
        assertEquals(Triple(UNIVERSITY, null, "- a cake"), notes.notes.value.single().let { Triple(it.space, it.projectId, it.body) })
        assertEquals("University" to null, model.uiState.value.let { it.space?.name to it.project })
        assertEquals("Moved to University" to "Undo", messages.current.value!!.let { it.text to it.action })
        messages.act(messages.current.value!!.id)
        runCurrent()
        assertEquals(Triple(PERSONAL, party.id, "- a cake"), notes.notes.value.single().let { Triple(it.space, it.projectId, it.body) })
    }
}
