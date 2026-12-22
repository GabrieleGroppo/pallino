package me.pallino.ui.notes

import androidx.lifecycle.ViewModelStore
import me.pallino.data.settings.HomeShortcut
import me.pallino.data.FakeProjectRepository
import me.pallino.data.FakeSettingsRepository
import me.pallino.data.FakeSpaceRepository
import me.pallino.data.FakeTaskRepository
import me.pallino.data.FakeTrashRepository
import me.pallino.data.FakeNoteRepository
import me.pallino.data.Note
import me.pallino.data.NoteId
import me.pallino.data.NoteType
import me.pallino.data.PERSONAL
import me.pallino.data.Space
import me.pallino.data.Task
import me.pallino.data.TaskId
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
        override suspend fun update(note: Note, from: Note?): Note? { calls += "update"; return fake.update(note, from) }
        override suspend fun commit(id: NoteId) { calls += "commit"; fake.commit(id) }
    }

    private fun TestScope.model(
        notes: NoteRepository, tasks: FakeTaskRepository = FakeTaskRepository(), compute: TestDispatcher, settings: FakeSettingsRepository = FakeSettingsRepository(),
        key: String = "note",
    ): NoteViewModel {
        val model = NoteViewModel(dinner.id, notes, tasks, FakeSpaceRepository(listOf(Space("Personal", id = PERSONAL), Space("University", id = UNIVERSITY))),
            FakeProjectRepository(), settings, FakeTrashRepository(), Messages(backgroundScope), backgroundScope,
            ExtractNoteTasks(settings, tasks, null, Clock.systemUTC()), compute)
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
            val j = model.uiState.value.joined?.takeIf { it.nth > seen } ?: return
            seen = j.nth
            type { mergeText(j.from, it, j.to) }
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
        assertEquals(null, model.uiState.value.joined)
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
        // the heading it starts with now is its name, the #tags written are the note's
        assertEquals("Menu", saved.title)
        assertEquals(listOf("dinner"), saved.tags)
        // Rename offers the one the text gives
        assertEquals("Menu", model.uiState.value.titleFromText)
        // nothing left to save after the pause
        advanceTimeBy(SAVE_PAUSE_MS + 1); runCurrent()
        assertEquals(listOf("update", "commit"), notes.calls)
    }

    @Test fun aNameGivenOverTheHeadingKeeps() = runTest {
        val named = dinner.copy(title = "Dinner menu", body = "# Menu\n- risotto")
        val notes = FakeNoteRepository(listOf(named))
        val model = model(notes, compute = StandardTestDispatcher(testScheduler))
        runCurrent()
        model.onAction(NoteAction.Edited("# Menu for ten\n- risotto"))
        model.onAction(NoteAction.FinishedEditing); runCurrent()
        assertEquals("Dinner menu", notes.notes.value.single().title)
        // Rename offers the one the text gives
        assertEquals("Menu for ten", model.uiState.value.titleFromText)
    }

    @Test fun aNameTakenFromTheTextFollowsIt() = runTest {
        val fresh = dinner.copy(title = "Shopping", body = "# Shopping\n- milk")
        val notes = FakeNoteRepository(listOf(fresh))
        val model = model(notes, compute = StandardTestDispatcher(testScheduler))
        runCurrent()
        model.onAction(NoteAction.Edited("# Groceries\n- milk"))
        model.onAction(NoteAction.SaveNow); runCurrent()
        assertEquals("Groceries", notes.notes.value.single().title)
        // Rename's field is empty: the name is the text's
        assertEquals("", model.uiState.value.shownTitle)
    }

    @Test fun renamingGivesTheNoteAName() = runTest {
        val fresh = dinner.copy(title = "Shopping", body = "# Shopping\n- milk")
        val notes = FakeNoteRepository(listOf(fresh))
        val model = model(notes, compute = StandardTestDispatcher(testScheduler))
        runCurrent()
        model.onAction(NoteAction.Renamed("  Weekly shop #home ")); runCurrent()
        val named = notes.notes.value.single()
        assertEquals("Weekly shop #home", named.title)
        // a #tag in the name is the note's, as one in its title was
        assertEquals(listOf("home"), named.tags)
        assertEquals("Weekly shop #home", model.uiState.value.shownTitle)
        // the text changing doesn't change a name given
        model.onAction(NoteAction.Edited("# Groceries\n- milk"))
        model.onAction(NoteAction.SaveNow); runCurrent()
        assertEquals("Weekly shop #home", notes.notes.value.single().title)
        // emptied, the name is the text's again, and follows it
        model.onAction(NoteAction.Renamed("")); runCurrent()
        assertEquals("Groceries", notes.notes.value.single().title)
        assertEquals(emptyList<String>(), notes.notes.value.single().tags)
        model.onAction(NoteAction.Edited("# Market\n- milk"))
        model.onAction(NoteAction.SaveNow); runCurrent()
        assertEquals("Market", notes.notes.value.single().title)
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

    @Test fun aNoteIsKeptOnHomeFromItsMenu() = runTest {
        val settings = FakeSettingsRepository()
        val model = model(FakeNoteRepository(listOf(dinner)), compute = StandardTestDispatcher(testScheduler), settings = settings)
        runCurrent()
        assertFalse(model.uiState.value.onHome)
        model.onAction(NoteAction.KeptOnHome(true)); runCurrent()
        assertTrue(model.uiState.value.onHome)
        assertEquals(listOf(HomeShortcut.Note(dinner.id)), settings.settings.value.homeShortcuts)
        model.onAction(NoteAction.KeptOnHome(false)); runCurrent()
        assertFalse(model.uiState.value.onHome)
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

    @Test fun linesMadeTasksAreTheNotesBlocksInItsSpaceWithItsTags() = runTest {
        val tasks = FakeTaskRepository()
        val tagged = dinner.copy(tags = listOf("party"))
        val model = model(FakeNoteRepository(listOf(tagged)), tasks, StandardTestDispatcher(testScheduler))
        runCurrent()
        val text = "Menu\n- [ ] book the caterer\n- dessert"
        val made = model.makeTasks(text, 1, 2)!!
        val all = tasks.getTasks().associateBy { it.title }
        assertEquals(setOf("Book the caterer", "Dessert"), all.keys)
        assertTrue(all.values.all { it.noteId == dinner.id && it.space == PERSONAL && "party" in it.tags })
        // the lines are the tasks' blocks, in the order they were written
        val inOrder = listOf("Book the caterer", "Dessert").map { all.getValue(it) }
        assertEquals("Menu\n" + inOrder.joinToString("\n") { "[[ts:${it.id.value}|${it.title}]]" }, made)
        // a heading, or nothing: no task
        assertEquals(null, model.makeTasks("# Menu", 0, 0))
    }

    @Test fun aTaskAttachedBelongsToTheNoteOnlyWhenItBelongedToNone() = runTest {
        val free = Task(TaskId("free"), PERSONAL, "Buy candles")
        val taken = Task(TaskId("taken"), PERSONAL, "Call the caterer", noteId = NoteId("other"))
        val tasks = FakeTaskRepository(listOf(free, taken))
        val model = model(FakeNoteRepository(listOf(dinner)), tasks, StandardTestDispatcher(testScheduler))
        runCurrent()
        model.onAction(NoteAction.TaskAttached(free.id))
        model.onAction(NoteAction.TaskAttached(taken.id))
        runCurrent()
        assertEquals(dinner.id, tasks.getTask(free.id)!!.noteId)
        assertEquals(NoteId("other"), tasks.getTask(taken.id)!!.noteId)
    }
}
