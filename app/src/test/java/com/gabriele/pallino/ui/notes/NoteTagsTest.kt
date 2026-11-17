package com.gabriele.pallino.ui.notes

import androidx.lifecycle.ViewModelStore
import com.gabriele.pallino.data.*
import com.gabriele.pallino.logic.notes.ExtractNoteTasks
import com.gabriele.pallino.ui.common.Messages
import java.time.Clock
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/** A note's tags are the #tags written in it: they follow the text as it is edited. */
@OptIn(ExperimentalCoroutinesApi::class)
class NoteTagsTest {
    private val store = ViewModelStore()
    @Before fun setup() { Dispatchers.setMain(StandardTestDispatcher()) }
    @After fun cleanup() { store.clear(); Dispatchers.resetMain() }

    private fun TestScope.model(notes: FakeNoteRepository, id: NoteId): NoteViewModel {
        val settings = FakeSettingsRepository()
        val tasks = FakeTaskRepository()
        val model = NoteViewModel(id, notes, tasks, FakeSpaceRepository(listOf(Space("Personal", id = PERSONAL))),
            FakeProjectRepository(), FakePlaceRepository(), settings, FakeTrashRepository(), Messages(backgroundScope), backgroundScope,
            ExtractNoteTasks(settings, tasks, null, Clock.systemUTC()), StandardTestDispatcher(testScheduler))
        store.put("note", model)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect {} }
        runCurrent()
        return model
    }

    @Test fun editingTheTextChangesTheTags() = runTest {
        val note = Note(NoteId("note"), PERSONAL, "Thesis", "Ideas #thesis #research", tags = listOf("thesis", "research"))
        val notes = FakeNoteRepository(listOf(note))
        val model = model(notes, note.id)
        model.onAction(NoteAction.Edited("Thesis", "Ideas #research #draft")); advanceTimeBy(SAVE_PAUSE_MS + 1); runCurrent()
        val saved = notes.notes.value.single()
        assertEquals("Ideas #research #draft", saved.body)
        assertEquals(listOf("research", "draft"), saved.tags)
    }

    @Test fun clearingDoneItemsTakesTheirTagsAndKeepsTheOthers() = runTest {
        // a list of before: "groceries" kept apart from the text
        val list = Note(NoteId("list"), PERSONAL, "Shopping", "- [ ] milk #dairy\n- [x] bread #bakery", tags = listOf("groceries", "dairy", "bakery"), type = NoteType.List)
        val notes = FakeNoteRepository(listOf(list))
        val model = model(notes, list.id)
        model.onAction(NoteAction.ClearDone); runCurrent()
        val saved = notes.notes.value.single()
        assertEquals("- [ ] milk #dairy", saved.body)
        assertEquals("Shopping #groceries", saved.title)
        assertEquals(listOf("groceries", "dairy"), saved.tags)
    }
}
