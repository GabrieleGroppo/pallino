package me.pallino.ui.pool

import androidx.compose.runtime.snapshots.Snapshot
import androidx.lifecycle.ViewModelStore
import me.pallino.data.projects.MAX_PROJECTS
import me.pallino.data.ME
import me.pallino.data.Project
import me.pallino.data.ProjectId
import me.pallino.data.Recurrence
import me.pallino.data.RepeatUnit
import me.pallino.data.Task
import me.pallino.data.TaskId
import me.pallino.data.settings.TaskGrouping
import me.pallino.logic.DayFilter
import me.pallino.logic.TaskFilters
import me.pallino.logic.pool.PoolFinding
import me.pallino.logic.pool.PoolPlace
import me.pallino.logic.pool.PoolTime
import me.pallino.ui.common.Messages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import me.pallino.ui.spaces.PROJECTS_FULL
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    @Test fun theListHasOnlyWhatTheFiltersLetThroughAndSaysWhenANewTaskIsnt() = runTest {
        val s = PoolSample()
        open(s)
        on(PoolAction.Filtered(TaskFilters(prio = 1)))
        assertEquals(listOf("Finish chapter 3"), state.sections.flatMap { it.tasks }.map(Task::title))
        assertEquals(1, state.here.toDo)
        // the user's page still counts everything
        assertEquals(10, state.stats.toDo)
        add("Water the plants")
        assertEquals("Added · Personal · Hidden by the filters", messages.current.value?.text)
        add("Call the bank !!!")
        assertEquals("Added · Personal", messages.current.value?.text)
        // a subtask let through without its task has its own row
        s.tasks.tasks.value = s.tasks.tasks.value.map { if (it.title == "Check the figures") it.copy(prio = 2) else it }
        on(PoolAction.Filtered(TaskFilters(prio = 2)))
        assertEquals(setOf("Check the figures", "Send the invitations"), state.sections.flatMap { it.tasks }.map(Task::title).toSet())
        assertEquals(listOf("Luca", "Marta"), state.people)
        on(PoolAction.Went(PoolPlace(s.uni.id)))
        assertEquals(emptyList<String>() to 1, state.people to state.here.toDo)
        on(PoolAction.Filtered(TaskFilters()))
        assertEquals(3, state.sections.filter { !it.isDone }.flatMap { it.tasks }.size + 1)
    }

    @Test fun aFilterIsKeptUnderANameRenamedAndTakenBackAfterItIsDeleted() = runTest {
        open(PoolSample())
        on(PoolAction.Filtered(TaskFilters(day = DayFilter.Overdue)))
        on(PoolAction.FilterKept("Late"))
        val late = state.savedFilters.single()
        assertEquals("Late" to TaskFilters(day = DayFilter.Overdue), late.name to late.filters)
        on(PoolAction.FilterRenamed(late.id, "Behind"))
        assertEquals("Behind", state.savedFilters.single().name)
        on(PoolAction.FilterDeleted(late.id))
        assertEquals(emptyList<Any>(), state.savedFilters)
        assertEquals("“Behind” deleted", messages.current.value?.text)
        undo()
        assertEquals(listOf("Behind"), state.savedFilters.map { it.name })
    }

    @Test fun aNewHashtagMakesItsProjectWhichGoesWithTheUndo() = runTest {
        val s = PoolSample()
        open(s)
        add("Look for flights #lisbon")
        assertEquals("lisbon", s.projects.projects.value.last().name.lowercase())
        assertEquals(s.projects.projects.value.last().id, s.task("Look for flights").projectId)
        undo()
        assertEquals(listOf(s.thesis, s.dinner, s.house, s.books), s.projects.projects.value)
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

    @Test fun onlyAProjectOrAPersonCallsForASpace() = runTest {
        val s = PoolSample()
        open(s)
        write("boiler")
        assertNull(state.reading?.named) // only looked for: it goes where it usually would, and nothing says otherwise
        assertTrue(state.reading?.target != null)
        write("boiler #thesis")
        assertEquals(s.uni.id, state.reading?.named?.id)
    }

    @Test fun aNewNoteIsEmptyAndWhereOneIs() = runTest {
        val s = PoolSample()
        open(s)
        on(PoolAction.Went(PoolPlace(s.uni.id, "thesis")))
        val empty = async { model.newNote() }.also { settle() }.await()
        s.notes.notes.value.first { it.id == empty }.let { assertEquals(listOf("", s.thesis.id, s.uni.id), listOf(it.body, it.projectId, it.space)) }
        assertEquals(13, s.tasks.tasks.value.size)
    }

    @Test fun aHashtagAloneShowsWhatIsUnderItAndWhatIsWrittenThenGoesThere() = runTest {
        val s = PoolSample()
        open(s)
        write("#thesis")
        assertEquals(PoolPlace(tag = "thesis"), state.reading?.opens)
        on(PoolAction.Entered)
        assertEquals("thesis", state.tag?.key)
        add("Ask for the new figures")
        assertEquals(s.thesis.id, s.task("Ask for the new figures").projectId)
        on(PoolAction.Went(state.place.out()))
        assertNull(state.tag)
    }

    @Test fun whatIsWrittenFindsWhatIsThere() = runTest {
        open(PoolSample())
        write("plumber")
        val f = state.reading!!.finding
        assertEquals(PoolFinding.Kind.Here, f.kind)
        assertEquals(listOf("Call the plumber about the boiler"), f.tasks.map { it.title })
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

    @Test fun theTagsOfBeforeAreNotShownAndStayOnTheTask() = runTest {
        val s = PoolSample()
        open(s)
        assertTrue(state.tags.none { it.key == "xmas" })
        val id = s.task("Buy the last presents").id
        assertNull(state.names[id])
        on(PoolAction.Opened(id))
        assertFalse("#" in model.draft.edit.text)
        on(PoolAction.Edited(written(model.draft.edit.text + " #house")))
        on(PoolAction.Closed)
        assertEquals(s.house.id to listOf("xmas"), s.task("Buy the last presents").let { it.projectId to it.tags })
    }

    @Test fun withNoRoomForAProjectTheTaskIsSavedAndSaysSo() = runTest {
        val s = PoolSample()
        s.projects.projects.value += List(MAX_PROJECTS) { Project(ProjectId("p$it"), s.home.id, "Project $it") }
        open(s)
        add("Look for flights #lisbon")
        assertNull(s.task("Look for flights").projectId)
        assertEquals("$PROJECTS_FULL. Saved without it", messages.current.value?.text)
    }

    @Test fun theListIsDividedAsChosenAndAProjectByDay() = runTest {
        val s = PoolSample()
        open(s)
        on(PoolAction.GroupedBy(TaskGrouping.Project))
        assertEquals(TaskGrouping.Project, s.settings.tasksPreferences.value.grouping)
        assertEquals(TaskGrouping.Project, state.grouping)
        // its tasks only: there they go by day, and out of it by project again
        on(PoolAction.Went(PoolPlace(tag = "thesis")))
        assertEquals(TaskGrouping.Day, state.grouping)
        assertTrue(TaskGrouping.Project !in state.groupings)
        on(PoolAction.Went(PoolPlace()))
        assertEquals(TaskGrouping.Project, state.grouping)
    }

    @Test fun aPriorityPickedIsWrittenOnTheLineAndSaved() = runTest {
        val s = PoolSample()
        open(s)
        on(PoolAction.Opened(s.task("Dentist").id))
        val before = s.task("Dentist")
        on(PoolAction.PrioritySet(2))
        assertEquals(before.copy(prio = 2), s.task("Dentist"))
        assertTrue("!!" in model.draft.edit.text)
        // another takes its place, and none leaves the line as it was
        on(PoolAction.PrioritySet(1))
        assertEquals(1, s.task("Dentist").prio)
        on(PoolAction.PrioritySet(4))
        assertEquals(before, s.task("Dentist"))
        assertFalse("!" in model.draft.edit.text)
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

    @Test fun aTagIsAFilterOfWhereOneIsAndComesOffFirst() = runTest {
        val s = PoolSample()
        open(s)
        on(PoolAction.Went(PoolPlace(s.uni.id)))
        val before = state.tags
        on(PoolAction.Went(PoolPlace(s.uni.id, "thesis")))
        assertEquals(before, state.tags)
        assertEquals("thesis", state.tag?.key)
        assertEquals(s.uni, state.space)
        on(PoolAction.Went(state.place.out()))
        assertEquals(PoolPlace(s.uni.id), state.place)
    }

    @Test fun theNumbersFollowTheTasks() = runTest {
        val s = PoolSample()
        open(s)
        assertEquals(1, state.stats.overdue) // the bill
        on(PoolAction.Toggled(s.task("Pay the electricity bill").id))
        assertEquals(0, state.stats.overdue)
    }

    @Test fun whatIsSaidIsLookedAtThenAdded() = runTest {
        val s = PoolSample()
        open(s)
        on(PoolAction.Said("Water the plants tomorrow, then call Anna, then write the notes project thesis"))
        assertEquals(3, model.spoken.value!!.tasks.size)
        assertEquals(0, s.tasks.tasks.value.count { it.title == "Call Anna" })
        on(PoolAction.SpokenDropped(1))
        // more is said: what was left out stays out
        on(PoolAction.Said("Buy balloons assign to Marta"))
        on(PoolAction.SpokenAdded)
        assertEquals(null, model.spoken.value)
        assertEquals(s.today.plusDays(1), s.task("Water the plants").day)
        assertEquals(s.thesis.id, s.task("Write the notes").projectId)
        assertEquals(listOf(s.club.id, "Marta"), s.task("Buy balloons").let { listOf(it.space, it.who) })
        assertEquals(0, s.tasks.tasks.value.count { it.title == "Call Anna" })
    }
}
