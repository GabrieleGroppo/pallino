package com.gabriele.pallino.ui.notes

import com.gabriele.pallino.data.settings.NotesLayout
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import com.gabriele.pallino.data.FakeNoteRepository
import com.gabriele.pallino.data.FakeProjectRepository
import com.gabriele.pallino.data.FakeSettingsRepository
import com.gabriele.pallino.data.FakeSpaceRepository
import com.gabriele.pallino.data.FakeTrashRepository
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.settings.SavedNoteFilter
import com.gabriele.pallino.logic.NO_PROJECT
import com.gabriele.pallino.logic.NO_TAG
import com.gabriele.pallino.logic.NoteFilters
import com.gabriele.pallino.logic.NoteKind
import com.gabriele.pallino.ui.common.Messages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NotesViewModelTest {
    private val models = ViewModelStore()
    @Before fun setMain() { Dispatchers.setMain(StandardTestDispatcher()) }
    @After fun cleanUp() { models.clear(); Dispatchers.resetMain() }

    private val space = SpaceId("s")
    private val a = NoteId("a")
    private val b = NoteId("b")
    private val c = NoteId("c")
    private val notes = FakeNoteRepository(listOf(
        Note(a, space, "A", "Text", tags = listOf("home")), Note(b, space, "B", "Text"), Note(c, space, "C", "Text", archived = true),
    ))
    private val trash = FakeTrashRepository()
    private val settings = FakeSettingsRepository()
    private lateinit var messages: Messages

    private fun TestScope.model(mode: NotesMode = NotesMode.Notes, saved: SavedStateHandle = SavedStateHandle()): NotesViewModel {
        messages = Messages(backgroundScope)
        val model = NotesViewModel(
            mode, notes, FakeSpaceRepository(listOf(Space("Space", palette = 0, id = space))), FakeProjectRepository(),
            settings, trash, messages, backgroundScope, saved, StandardTestDispatcher(testScheduler),
        )
        models.put("notes", model)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect {} }
        runCurrent()
        return model
    }

    private fun NotesViewModel.selected() = uiState.value.selected
    private fun TestScope.act(model: NotesViewModel, vararg actions: NotesAction) {
        actions.forEach { model.onAction(it); runCurrent() }
    }
    private fun archived(id: NoteId) = notes.notes.value.first { it.id == id }.archived

    /** The message's button, tapped. */
    private fun TestScope.undo() {
        messages.act(messages.current.value!!.id)
        runCurrent()
    }

    @Test fun selectingAddsAndTakesAwayAndTheLastOneEndsIt() = runTest {
        val model = model()
        assertTrue(model.selected().isEmpty())
        act(model, NotesAction.SelectionToggled(a), NotesAction.SelectionToggled(b))
        assertEquals(setOf(a, b), model.selected())
        act(model, NotesAction.SelectionToggled(a))
        assertEquals(setOf(b), model.selected())
        act(model, NotesAction.SelectionToggled(b))
        assertTrue(model.selected().isEmpty())
    }

    @Test fun theNotesAreCardsUntilTheyAreShownAsAList() = runTest {
        val model = model()
        assertEquals(NotesLayout.Grid, model.uiState.value.layout)
        act(model, NotesAction.LayoutChanged(NotesLayout.List))
        assertEquals(NotesLayout.List, settings.notesPreferences.value.layout)
        assertEquals(NotesLayout.List, model.uiState.value.layout)
        // the archive shows them as Notes does
        assertEquals(NotesLayout.List, model(NotesMode.Archive).uiState.value.layout)
    }

    @Test fun clearingEndsTheSelection() = runTest {
        val model = model()
        act(model, NotesAction.SelectionToggled(a), NotesAction.SelectionToggled(b), NotesAction.SelectionCleared)
        assertTrue(model.selected().isEmpty())
    }

    @Test fun aSelectionSurvivesTheProcess() = runTest {
        val model = model(saved = SavedStateHandle(mapOf("selected" to arrayListOf("a"))))
        assertEquals(setOf(a), model.selected())
    }

    @Test fun archivingTheSelectedEndsTheSelectionAndCanBeUndone() = runTest {
        val model = model()
        act(model, NotesAction.SelectionToggled(a), NotesAction.SelectionToggled(b), NotesAction.ArchiveSelected)
        assertTrue(archived(a) && archived(b))
        assertTrue(model.selected().isEmpty())
        assertEquals("2 notes archived", messages.current.value?.text)
        undo()
        assertFalse(archived(a) || archived(b))
    }

    @Test fun pinningTheSelectedPinsThemOrUnpinsThemWhenTheyAllAre() = runTest {
        fun pinned(id: NoteId) = notes.notes.value.first { it.id == id }.pinned
        val model = model()
        act(model, NotesAction.SelectionToggled(a), NotesAction.SelectionToggled(b), NotesAction.PinSelected)
        assertTrue(pinned(a) && pinned(b))
        assertTrue(model.selected().isEmpty())
        assertEquals("2 notes pinned", messages.current.value?.text)
        undo()
        assertFalse(pinned(a) || pinned(b))
        act(model, NotesAction.SelectionToggled(a), NotesAction.PinSelected)
        act(model, NotesAction.SelectionToggled(a), NotesAction.PinSelected)
        assertFalse(pinned(a))
        assertEquals("1 note unpinned", messages.current.value?.text)
    }

    @Test fun pinningSomePinnedAndSomeNotPinsTheOthersAndUndoLeavesThePinnedAsTheyWere() = runTest {
        fun pinned(id: NoteId) = notes.notes.value.first { it.id == id }.pinned
        val model = model()
        act(model, NotesAction.SelectionToggled(a), NotesAction.PinSelected)
        assertTrue(pinned(a))
        act(model, NotesAction.SelectionToggled(a), NotesAction.SelectionToggled(b), NotesAction.PinSelected)
        assertTrue(pinned(a) && pinned(b))
        assertEquals("1 note pinned", messages.current.value?.text)
        undo()
        assertTrue(pinned(a))
        assertFalse(pinned(b))
    }

    @Test fun inTheArchiveTheSelectedComeBackAndCanBeUndone() = runTest {
        val model = model(NotesMode.Archive)
        act(model, NotesAction.SelectionToggled(c), NotesAction.ArchiveSelected)
        assertFalse(archived(c))
        assertEquals("1 note back in Notes", messages.current.value?.text)
        undo()
        assertTrue(archived(c))
    }

    @Test fun deletingTheSelectedEndsTheSelectionAndCanBeUndone() = runTest {
        val model = model()
        act(model, NotesAction.SelectionToggled(a), NotesAction.SelectionToggled(b), NotesAction.DeleteSelected)
        assertEquals(listOf(c), notes.notes.value.map { it.id })
        assertTrue(model.selected().isEmpty())
        assertEquals("2 notes deleted", messages.current.value?.text)
        undo()
        assertEquals(2, trash.restored.size)
        assertEquals("Put back", messages.current.value?.text)
    }

    @Test fun whatAFilterHidesLeavesTheSelectionAndIsNotActedOn() = runTest {
        val model = model()
        act(model, NotesAction.SelectionToggled(a), NotesAction.SelectionToggled(b), NotesAction.TagPicked("home"))
        assertEquals(setOf(a), model.selected())
        act(model, NotesAction.ArchiveSelected)
        assertTrue(archived(a))
        assertFalse(archived(b))
    }

    @Test fun aNoteThatGoesLeavesTheSelection() = runTest {
        val model = model()
        act(model, NotesAction.SelectionToggled(a), NotesAction.SelectionToggled(b))
        notes.notes.value = notes.notes.value.filterNot { it.id == a }
        runCurrent()
        assertEquals(setOf(b), model.selected())
    }

    @Test fun withNothingLeftSelectedNothingHappens() = runTest {
        val model = model()
        act(model, NotesAction.SelectionToggled(a))
        notes.notes.value = notes.notes.value.filterNot { it.id == a }
        runCurrent()
        act(model, NotesAction.DeleteSelected)
        assertNull(messages.current.value)
    }

    private fun NotesViewModel.filters() = uiState.value.filters
    private fun NotesViewModel.names() = uiState.value.savedFilters.map { it.name }

    @Test fun theFiltersAppliedAreKeptUnderANameAndATapAppliesThemOrTakesThemOff() = runTest {
        val model = model()
        act(model, NotesAction.ScopePicked(space), NotesAction.ProjectPicked(NO_PROJECT))
        act(model, NotesAction.FiltersChanged(model.filters().copy(tag = "home")), NotesAction.FilterSaved("Home"))
        val kept = model.uiState.value.savedFilters.single()
        assertEquals("Home", kept.name)
        assertEquals(NoteFilters(tag = "home"), kept.filters)
        assertEquals(kept, model.uiState.value.appliedFilter)
        // taken off, the project shown stays; applied, it stays too
        act(model, NotesAction.SavedFilterPicked(kept.id))
        assertEquals(NoteFilters(project = NO_PROJECT), model.filters())
        assertNull(model.uiState.value.appliedFilter)
        act(model, NotesAction.SavedFilterPicked(kept.id))
        assertEquals(NoteFilters(project = NO_PROJECT, tag = "home"), model.filters())
        assertEquals(listOf(a), (model.uiState.value.pinned + model.uiState.value.others).map { it.id })
    }

    @Test fun aKeptFilterIsRenamedAndADeletedOneComesBackInItsPlace() = runTest {
        val model = model()
        act(model, NotesAction.FiltersChanged(NoteFilters(tag = "home")), NotesAction.FilterSaved("Home"))
        act(model, NotesAction.FiltersChanged(NoteFilters(kind = NoteKind.Bookmarks)), NotesAction.FilterSaved("Lists"))
        val first = model.uiState.value.savedFilters.first()
        act(model, NotesAction.SavedFilterRenamed(first.id, "At home"))
        assertEquals(listOf("At home", "Lists"), model.names())
        act(model, NotesAction.SavedFilterDeleted(first.id))
        assertEquals(listOf("Lists"), model.names())
        undo()
        assertEquals(listOf("At home", "Lists"), model.names())
    }

    @Test fun aKeptFilterForATagNothingHereHasIsNotOffered() = runTest {
        val model = model()
        settings.updateSavedNoteFilters {
            it.with(SavedNoteFilter("Work", NoteFilters(tag = "work"))).with(SavedNoteFilter("Untagged", NoteFilters(tag = NO_TAG)))
        }
        runCurrent()
        assertEquals(listOf("Untagged"), model.names())
        // its name is still taken
        assertEquals(listOf("Work", "Untagged"), model.uiState.value.filterNames)
    }
}
