package me.pallino.ui.pool

import me.pallino.data.Note
import me.pallino.data.NoteId
import me.pallino.data.NoteType
import me.pallino.data.settings.SavedNoteFilter
import me.pallino.logic.NoteContent
import me.pallino.logic.NoteFilters
import me.pallino.logic.pool.NoteWhen
import me.pallino.logic.pool.PoolFinding
import me.pallino.logic.pool.wordsOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import me.pallino.ui.common.Messages
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PoolNotesViewModelTest {
    private val s = PoolSample()
    private lateinit var model: PoolNotesViewModel
    private lateinit var messages: Messages
    private val state get() = model.uiState.value

    private fun TestScope.open() {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        messages = Messages(backgroundScope)
        model = s.notesModel(messages, dispatcher)
        backgroundScope.launch { model.uiState.collect {} }
        runCurrent()
    }
    @After fun cleanUp() = Dispatchers.resetMain()

    private fun TestScope.on(action: PoolNotesAction) { model.onAction(action); runCurrent() }
    private fun ids(found: List<PoolNoteUi>?) = found?.map { it.id.value }

    @Test fun theLastWrittenIsFirstWithoutTheArchivedAndTheTemplates() = runTest {
        s.notes.notes.value += listOf(
            Note(NoteId("old"), s.home.id, "Old", "Kept away.", archived = true), Note(NoteId("form"), s.home.id, "Form", "Name:", type = NoteType.Template),
            Note(NoteId("before"), s.home.id, "Before", "With no date."),
        )
        open()
        assertEquals(listOf(NoteWhen.Time.Today, NoteWhen.Time.Yesterday, NoteWhen.Time.Month, NoteWhen.Time.Unknown), state.sections.map { it.at.time })
        assertEquals(listOf("n1", "n2", "n3", "before"), state.sections.flatMap { l -> l.notes.map { it.id.value } })
        assertEquals(1 to 2, state.sections[1].notes.single().todos)
        assertEquals(listOf("Thesis"), state.sections[0].notes.single().names)
        on(PoolNotesAction.Narrowed(s.uni.id, setOf(s.thesis.id)))
        assertEquals(2, state.count)
    }

    @Test fun allTheWordsAreLookedForInTheWholeTextHereThenElsewhere() = runTest {
        open()
        on(PoolNotesAction.LookedFor(listOf("tables", "appen"), null))
        assertEquals(listOf("n1"), ids(state.found))
        assertEquals("The tables go in the appendix.", state.found!!.single().text)
        on(PoolNotesAction.Narrowed(s.home.id, null))
        assertEquals(PoolFinding.Kind.Elsewhere, state.kind)
        on(PoolNotesAction.LookedFor(listOf("boiler"), null))
        assertEquals(PoolFinding.Kind.Here to listOf("n3"), state.kind to ids(state.found))
        // the project after "#" narrows it too, and one that isn't there finds nothing
        on(PoolNotesAction.LookedFor(emptyList(), setOf(s.thesis.id)))
        assertEquals(listOf("n1", "n2"), ids(state.found))
        on(PoolNotesAction.LookedFor(listOf("boiler"), emptySet()))
        assertEquals(PoolFinding.Kind.Nothing, state.kind)
        on(PoolNotesAction.Left)
        assertEquals(null, state.found)
    }

    @Test fun theArchivedAndTheTemplatesAreFoundByTheirWordsAfterTheOthers() = runTest {
        s.notes.notes.value += listOf(
            Note(NoteId("old"), s.home.id, "Boiler", "Kept away.", archived = true, projectId = s.house.id),
            Note(NoteId("form"), s.uni.id, "Form", "Name of the plumber:", type = NoteType.Template, projectId = s.thesis.id),
        )
        open()
        on(PoolNotesAction.LookedFor(listOf("boiler"), null))
        assertEquals(listOf("n3", "old"), ids(state.found))
        // a project alone has the ones its list has
        on(PoolNotesAction.LookedFor(emptyList(), setOf(s.thesis.id)))
        assertEquals(listOf("n1", "n2"), ids(state.found))
        // where one is there is only a template: it doesn't hide the note elsewhere
        on(PoolNotesAction.Narrowed(s.uni.id, null))
        on(PoolNotesAction.LookedFor(listOf("plumber"), null))
        assertEquals(PoolFinding.Kind.Elsewhere to listOf("n3", "form"), state.kind to ids(state.found))
        on(PoolNotesAction.LookedFor(listOf("name", "plumber"), null))
        assertEquals(PoolFinding.Kind.Here to listOf("form"), state.kind to ids(state.found))
    }

    @Test fun aNoteIsInEveryProjectItsTagsCallUp() = runTest {
        s.notes.notes.value += Note(NoteId("both"), s.home.id, "Shelves", "For the #books room.", tags = listOf("books"), projectId = s.house.id)
        open()
        assertEquals(listOf("house", "books"), state.sections.flatMap { it.notes }.single { it.id == NoteId("both") }.names)
        listOf(s.house, s.books).forEach { p ->
            on(PoolNotesAction.Narrowed(null, setOf(p.id)))
            assertEquals(listOf("both"), state.sections.flatMap { l -> ids(l.notes)!! })
        }
    }

    /** Earlier builds made a note for the day, called by its date: it is a note like the others. */
    @Test fun aNoteCalledByADateIsLikeTheOthers() = runTest {
        s.notes.notes.value += listOf(Note(NoteId("day"), s.home.id, "2026-10-01", "- [x] rested\nA quiet one."), Note(NoteId("empty"), s.home.id, "2026-10-02", ""))
        open()
        val rows = state.sections.flatMap { it.notes }.associateBy { it.id.value }
        assertEquals("✓ rested" to "A quiet one.", rows.getValue("day").let { it.title to it.text })
        assertEquals("2026-10-02", rows.getValue("empty").title)
        assertEquals(setOf(s.thesis.id), state.projects)
        on(PoolNotesAction.LookedFor(wordsOf("2026-10-01"), null))
        assertEquals(listOf("day"), ids(state.found))
    }

    @Test fun theFiltersKeptInEarlierVersionsAreThereAndMoreCanBe() = runTest {
        // one with a tag, from when tags could be chosen
        s.settings.updateSavedNoteFilters { it.with(SavedNoteFilter("Shopping", NoteFilters(tag = "shopping"), id = "1")) }
        s.notes.notes.value += Note(NoteId("list"), s.home.id, "List", "- [ ] milk #shopping")
        open()
        on(PoolNotesAction.FiltersPut(state.savedFilters.single().filters))
        assertEquals(listOf("list"), state.sections.flatMap { ids(it.notes)!! })
        on(PoolNotesAction.FiltersPut(NoteFilters(content = NoteContent.NoChecklist)))
        assertEquals(listOf("n1", "n3"), state.sections.flatMap { ids(it.notes)!! })
        on(PoolNotesAction.FilterKept("Only words"))
        assertEquals(listOf("Shopping", "Only words"), state.savedFilters.map { it.name })
        on(PoolNotesAction.FilterDeleted("1"))
        assertEquals(listOf("Only words"), state.savedFilters.map { it.name })
        messages.act(messages.current.value!!.id)
        runCurrent()
        assertEquals(listOf("Shopping", "Only words"), state.savedFilters.map { it.name })
        // nothing there with them on: it isn't as if there were no notes
        on(PoolNotesAction.FiltersPut(NoteFilters(content = NoteContent.Done)))
        assertEquals(0 to true, state.count to state.filters.any)
    }
}
