package me.pallino.ui.pool

import androidx.compose.runtime.snapshots.Snapshot
import androidx.lifecycle.ViewModelStore
import me.pallino.data.ME
import me.pallino.data.Recurrence
import me.pallino.data.RepeatUnit
import me.pallino.data.Task
import me.pallino.data.TaskId
import me.pallino.logic.pool.PoolFinding
import me.pallino.logic.pool.PoolPlace
import me.pallino.logic.pool.PoolTime
import me.pallino.ui.common.Messages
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PoolViewModelTest {
    private val models = ViewModelStore()
    @Before fun setMain() { Dispatchers.setMain(StandardTestDispatcher()) }
    @After fun cleanUp() { models.clear(); Dispatchers.resetMain() }

    private lateinit var messages: Messages
    private lateinit var model: PoolViewModel
    private val state get() = model.uiState.value

    private fun TestScope.open(s: PoolSample) {
        messages = Messages(backgroundScope)
        model = s.model(backgroundScope, messages, StandardTestDispatcher(testScheduler))
        models.put("pool", model)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect {} }
        settle()
    }

    /** What was written reaches the flows that follow it, and what they start is done. */
    private fun TestScope.settle() {
        Snapshot.sendApplyNotifications()
        runCurrent()
        Snapshot.sendApplyNotifications()
        runCurrent()
    }

    private fun TestScope.on(action: PoolAction) { model.onAction(action); settle() }
    private fun TestScope.write(text: String) = on(PoolAction.Written(written(text)))
    private fun TestScope.add(text: String) { write(text); on(PoolAction.Entered) }
    private fun TestScope.undo() { messages.act(messages.current.value!!.id); settle() }
    private fun PoolUiState.titles(time: PoolTime) = sections.filter { it.time == time }.flatMap { it.tasks }.map(Task::title)

    @Test fun aLineIsAddedWithItsDayItsHourAndTheProjectItCallsUp() = runTest {
        val s = PoolSample()
        open(s)
        add("Print the cover tomorrow at 18 #thesis")
        val t = s.task("Print the cover")
        assertEquals(listOf(s.uni.id, s.thesis.id, s.today.plusDays(1), "6:00 PM", ME), listOf(t.space, t.projectId, t.day, t.time, t.who))
        assertEquals("Added · Tomorrow · #Thesis · University", messages.current.value?.text)
        assertEquals("", model.draft.line.text)
        assertEquals(t.id, state.added)
        assertTrue("Print the cover" in state.titles(PoolTime.Tomorrow))
        undo()
        assertTrue(s.tasks.tasks.value.none { it.title == "Print the cover" })
        assertTrue(s.thesis in s.projects.projects.value)
    }

    @Test fun aNewHashtagMakesItsProjectWhichGoesWithTheUndo() = runTest {
        val s = PoolSample()
        open(s)
        add("Look for flights #lisbon")
        assertEquals("lisbon", s.projects.projects.value.last().name.lowercase())
        assertEquals(s.projects.projects.value.last().id, s.task("Look for flights").projectId)
        undo()
        assertEquals(listOf(s.thesis, s.dinner), s.projects.projects.value)
    }

    @Test fun aProjectMadeByALineStaysIfSomethingElseIsInIt() = runTest {
        val s = PoolSample()
        open(s)
        add("Look for flights #lisbon")
        val first = messages.current.value!!
        val project = s.projects.projects.value.last()
        s.tasks.tasks.value += Task(TaskId("other"), s.home.id, "Pack", projectId = project.id)
        messages.act(first.id)
        settle()
        assertTrue(project in s.projects.projects.value)
    }

    @Test fun aHashtagAloneOpensItsPageAndWhatIsWrittenThereGoesUnderIt() = runTest {
        val s = PoolSample()
        open(s)
        write("#thesis")
        assertEquals(PoolPlace(tag = "thesis"), state.reading?.opens)
        on(PoolAction.Entered)
        assertEquals("thesis", state.tag?.key)
        assertEquals("Thesis", state.notes.single().note?.title)
        assertEquals(1, state.notes.single().others)
        add("Ask for the new figures")
        assertEquals(s.thesis.id, s.task("Ask for the new figures").projectId)
        on(PoolAction.Went(state.place.out()))
        assertNull(state.tag)
    }

    @Test fun whatIsWrittenFindsWhatIsThereNotesToo() = runTest {
        open(PoolSample())
        write("plumber")
        val f = state.reading!!.finding
        assertEquals(PoolFinding.Kind.Here, f.kind)
        assertEquals(listOf("Call the plumber about the boiler"), f.tasks.map { it.title })
        // only its text says so
        assertEquals(listOf("Boiler"), f.notes.map { it.title })
        on(PoolAction.Cleared)
        assertNull(state.reading)
    }

    @Test fun aPersonTakesTheLineToTheirSpace() = runTest {
        val s = PoolSample()
        open(s)
        add("Order the flowers @marta")
        val t = s.task("Order the flowers")
        assertEquals(s.club.id to "Marta", t.space to t.who)
    }

    @Test fun aListPastedIsATaskToALineAndOneUndoTakesItBack() = runTest {
        val s = PoolSample()
        open(s)
        write("milk\neggs tomorrow\n\nbread")
        assertEquals(s.today.plusDays(1), s.task("Eggs").day)
        assertEquals("3 tasks added", messages.current.value?.text)
        undo()
        assertEquals(13, s.tasks.tasks.value.size)
    }

    @Test fun enterTwiceAddsOnce() = runTest {
        val s = PoolSample()
        open(s)
        write("Buy stamps")
        model.onAction(PoolAction.Entered)
        model.onAction(PoolAction.Entered)
        settle()
        s.task("Buy stamps")
    }

    @Test fun theOpenTaskIsChangedByWritingAndKeepsWhatTheLineDoesNotSay() = runTest {
        val s = PoolSample()
        s.tasks.tasks.value = s.tasks.tasks.value.map { if (it.title == "Dentist") it.copy(desc = "Bring the X-rays", recurrence = Recurrence(RepeatUnit.Week)) else it }
        open(s)
        val id = s.task("Dentist").id
        on(PoolAction.Opened(id))
        assertTrue(model.draft.edit.text, model.draft.edit.text.startsWith("Dentist"))
        on(PoolAction.Edited(written(model.draft.edit.text.replace("Dentist", "Dentist in via Roma") + " #health")))
        on(PoolAction.Closed)
        val t = s.task("Dentist in via Roma")
        assertEquals(id, t.id)
        assertEquals(listOf("Bring the X-rays", Recurrence(RepeatUnit.Week), s.today.plusDays(20), "9:30 AM"), listOf(t.desc, t.recurrence, t.day, t.time))
        assertEquals("health", s.projects.projects.value.single { it.id == t.projectId }.name.lowercase())
        assertNull(state.opened)
    }

    @Test fun openedAndClosedATaskStaysAsItWas() = runTest {
        val s = PoolSample()
        open(s)
        val before = s.tasks.tasks.value
        before.forEach { on(PoolAction.Opened(it.id)); on(PoolAction.Closed) }
        assertEquals(before, s.tasks.tasks.value)
    }

    @Test fun aDayPickedIsWrittenOnTheLineAndSaved() = runTest {
        val s = PoolSample()
        open(s)
        on(PoolAction.Opened(s.task("Dentist").id))
        on(PoolAction.DaySet(s.today.plusDays(1)))
        assertEquals(s.today.plusDays(1) to "9:30 AM", s.task("Dentist").let { it.day to it.time })
        on(PoolAction.DaySet(null))
        assertNull(s.task("Dentist").day)
    }

    @Test fun anotherSpaceTakesTheTaskItsSubtasksAndItsProjectsName() = runTest {
        val s = PoolSample()
        open(s)
        on(PoolAction.Opened(s.task("Finish chapter 3").id))
        on(PoolAction.SpaceSet(s.home.id))
        val project = s.projects.projects.value.single { it.space == s.home.id }
        assertEquals("Thesis", project.name)
        listOf("Finish chapter 3", "Check the figures", "Rewrite the opening").forEach { assertEquals(it, s.home.id to project.id, s.task(it).let { t -> t.space to t.projectId }) }
        // two spaces have it now, and it is still one tag
        assertEquals(setOf(s.home.id, s.uni.id), state.tags.single { it.key == "thesis" }.spaces.toSet())
    }

    @Test fun tickedItLeavesTheListAndTheUndoBringsItBack() = runTest {
        val s = PoolSample()
        open(s)
        on(PoolAction.Toggled(s.task("Buy the last presents").id))
        assertTrue(s.task("Buy the last presents").done)
        assertTrue("Buy the last presents" !in state.titles(PoolTime.Tomorrow))
        undo()
        assertTrue("Buy the last presents" in state.titles(PoolTime.Tomorrow))
    }

    @Test fun deletedFromItsSheetItCanBeRestored() = runTest {
        val s = PoolSample()
        open(s)
        on(PoolAction.Opened(s.task("Dentist").id))
        on(PoolAction.Deleted)
        assertNull(state.opened)
        assertTrue(s.tasks.tasks.value.none { it.title == "Dentist" })
        undo()
        assertEquals(listOf(1L), s.trash.restored)
    }

    @Test fun aTagWithoutANoteGetsOneInItsProject() = runTest {
        val s = PoolSample()
        open(s)
        on(PoolAction.Went(PoolPlace(tag = "charitydinner")))
        assertNull(state.notes.single().note)
        on(PoolAction.NoteWanted(s.club.id))
        val note = s.notes.notes.value.single { it.title == "Charity dinner" }
        assertEquals(s.club.id to s.dinner.id, note.space to note.projectId)
        assertEquals(note.id, state.newNote)
        assertNotNull(state.notes.single().note)
    }

    @Test fun whatIsHeardIsAdded() = runTest {
        val s = PoolSample()
        open(s)
        on(PoolAction.Heard(listOf("Water the plants tomorrow", "Call Anna")))
        assertEquals(s.today.plusDays(1), s.task("Water the plants").day)
        s.task("Call Anna")
    }
}
