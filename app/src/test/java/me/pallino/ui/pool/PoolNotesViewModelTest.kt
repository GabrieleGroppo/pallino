package me.pallino.ui.pool

import me.pallino.data.Note
import me.pallino.data.NoteId
import me.pallino.data.NoteType
import me.pallino.logic.pool.NoteWhen
import me.pallino.logic.pool.PoolFinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PoolNotesViewModelTest {
    private val s = PoolSample()
    private lateinit var model: PoolNotesViewModel
    private val state get() = model.uiState.value

    private fun TestScope.open() {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        model = s.notesModel(dispatcher)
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
        assertEquals("Thesis", state.sections[0].notes.single().name)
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
}
