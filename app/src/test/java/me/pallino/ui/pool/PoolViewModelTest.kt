package me.pallino.ui.pool

import me.pallino.data.ai.AiEngine
import me.pallino.data.ai.AiExtraction
import me.pallino.data.ai.AiProvider
import me.pallino.data.ai.AiTask
import me.pallino.data.ai.TaskExtractionRequest
import me.pallino.logic.pool.PoolTarget
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceTimeBy
import java.time.LocalDate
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
import me.pallino.data.Reminder
import java.time.LocalTime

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
        assertEquals(listOf(s.home, s.home, s.uni), model.spoken.value!!.cards.map { it.target.space })
        assertEquals(0, s.tasks.tasks.value.count { it.title == "Call Anna" })
        on(PoolAction.SpokenDropped(card(1)))
        // more is said: what was left out stays out
        on(PoolAction.Said("Buy balloons assign to Marta"))
        on(PoolAction.SpokenAdded)
        assertEquals(null, model.spoken.value)
        assertEquals(s.today.plusDays(1), s.task("Water the plants").day)
        assertEquals(s.thesis.id, s.task("Write the notes").projectId)
        assertEquals(listOf(s.club.id, "Marta"), s.task("Buy balloons").let { listOf(it.space, it.who) })
        assertEquals(0, s.tasks.tasks.value.count { it.title == "Call Anna" })
        undo()
        assertEquals(0, s.tasks.tasks.value.count { it.title in listOf("Water the plants", "Write the notes", "Buy balloons") })
    }

    /** An AI that answers with what [answers] says of the words, and remembers what it was [asked]. */
    private class FakeAi(var answers: (TaskExtractionRequest) -> AiExtraction) : AiProvider {
        val asked = mutableListOf<TaskExtractionRequest>()
        override suspend fun extractTasks(engine: AiEngine, request: TaskExtractionRequest): AiExtraction { asked += request; delay(500); return answers(request) }
    }

    /** The id of the card at [index]. */
    private fun card(index: Int) = model.spoken.value!!.cards[index].id

    private fun TestScope.wait(ms: Long) { advanceTimeBy(ms); settle() }
    private fun found(vararg tasks: AiTask) = AiExtraction.Success(tasks.toList())

    @Test fun theTasksComeWhileOneSpeaksEachInTheSpaceTheAiUnderstood() = runTest {
        val ai = FakeAi { r ->
            val exam = AiTask("Study for the exam", evidence = "study for the exam", space = 1)
            when {
                "gym" in r.text -> found(exam.copy(day = LocalDate.of(2026, 12, 28), evidence = "study for the exam no wait on Monday"), AiTask("Go to the gym", evidence = "go to the gym"))
                else -> found(exam)
            }
        }
        val s = PoolSample(ai = ai)
        open(s)
        on(PoolAction.Hearing("study for"))
        on(PoolAction.Hearing("study for the exam"))
        assertEquals("nothing is asked of who is speaking", 0, ai.asked.size)
        assertEquals("study for the exam", model.spoken.value!!.unread)
        wait(1000)
        assertEquals(listOf("Personal", "University", "Rotaract"), ai.asked.single().spaces!!.map { it.name })
        assertTrue(model.spoken.value!!.reading)
        wait(600)
        val first = model.spoken.value!!
        assertEquals("" to false, first.unread to first.reading)
        assertEquals(s.uni, first.cards.single().target.space)
        // it is read again from the start: what is said after can change it, and it is still the same card
        on(PoolAction.Hearing("study for the exam no wait on Monday and go to the gym"))
        assertEquals("no wait on Monday and go to the gym", model.spoken.value!!.unread)
        wait(1000)
        assertEquals("not so soon after the last time", 1, ai.asked.size)
        wait(4000)
        val then = model.spoken.value!!
        assertEquals(listOf("Study for the exam", "Go to the gym"), then.cards.map { it.task.task.title })
        assertEquals(LocalDate.of(2026, 12, 28), then.cards[0].task.task.day)
        assertEquals(first.cards[0].id, then.cards[0].id)
        assertEquals(s.home, then.cards[1].target.space)
        // it is over, and all of it was read: it isn't asked again
        on(PoolAction.Said("study for the exam no wait on Monday and go to the gym"))
        assertFalse(model.spoken.value!!.reading)
        assertEquals(2, ai.asked.size)
        on(PoolAction.SpokenAdded)
        assertEquals(s.uni.id, s.task("Study for the exam").space)
    }

    @Test fun aSpacePickedOnACardIsKeptAsMoreIsSaid() = runTest {
        val ai = FakeAi { r -> found(*listOfNotNull(
            AiTask("Send the budget", evidence = "send the budget", space = 1, project = "Thesis"),
            AiTask("Call Marta", evidence = "call Marta", space = 2).takeIf { "Marta" in r.text }, AiTask("Buy milk", evidence = "buy milk").takeIf { "milk" in r.text },
        ).toTypedArray()) }
        val s = PoolSample(ai = ai)
        open(s)
        on(PoolAction.Said("send the budget and buy milk"))
        wait(600)
        assertEquals(PoolTarget(s.uni, "Thesis"), model.spoken.value!!.cards[0].target)
        on(PoolAction.SpokenSpacePicked(card(0), s.club.id))
        // the project is of the other space: it isn't made again here
        assertEquals(PoolTarget(s.club), model.spoken.value!!.cards[0].target)
        on(PoolAction.SpokenDropped(card(1)))
        on(PoolAction.Said("and call Marta"))
        wait(600)
        assertEquals("send the budget and buy milk. and call Marta", ai.asked.last().text)
        assertEquals(listOf("Send the budget", "Call Marta"), model.spoken.value!!.cards.map { it.task.task.title })
        assertEquals(PoolTarget(s.club), model.spoken.value!!.cards[0].target)
        on(PoolAction.SpokenAdded)
        assertEquals(listOf(s.club.id, null), s.task("Send the budget").let { listOf(it.space, it.projectId) })
        assertEquals(1, s.projects.projects.value.count { it.name == "Thesis" })
    }

    /** Opens the card at [index], writes what [line] and [desc] make of what is there, and closes it. */
    private fun TestScope.changes(index: Int, desc: (String) -> String = { it }, line: (String) -> String = { it }) {
        on(PoolAction.SpokenOpened(card(index)))
        on(PoolAction.SpokenWritten(written(line(model.draft.card!!.line.text))))
        on(PoolAction.SpokenDescribed(written(desc(model.draft.card!!.desc.text))))
        on(PoolAction.SpokenKept)
        assertEquals(null, model.draft.card)
    }

    @Test fun aCardIsChangedAsItsLineAndStaysSoAsMoreIsSaid() = runTest {
        var day = LocalDate.of(2026, 12, 24)
        val ai = FakeAi { r -> found(*listOfNotNull(
            AiTask("Study the tower of computation", description = "Start from the sofixoray", evidence = "study the tower of computation", day = day, reminders = listOf(Reminder.Before(30)), location = "Library", space = 1, project = "Thesis"),
            AiTask("Buy milk", evidence = "buy milk").takeIf { "milk" in r.text },
        ).toTypedArray()) }
        val s = PoolSample(ai = ai)
        open(s)
        on(PoolAction.Said("study the tower of computation"))
        wait(600)
        on(PoolAction.SpokenOpened(card(0)))
        assertEquals("Study the tower of computation tomorrow #Thesis at Library ;30m", model.draft.card!!.line.text)
        on(PoolAction.SpokenKept)
        changes(0, desc = { it.replace("sofixoray", "suffix array") }) { it.replace("tower", "theory") + " !!" }
        fun shown() = model.spoken.value!!.cards[0].task.task.run { listOf(title, desc, day, prio, location, reminders) }
        val changed = listOf("Study the theory of computation", "Start from the suffix array", day, 2, "Library", listOf(Reminder.Before(30)))
        assertEquals(changed, shown())
        assertEquals(PoolTarget(s.uni, "Thesis"), model.spoken.value!!.cards[0].target)
        // all of it is read again: what was changed stays, and what wasn't can still be corrected by voice
        day = LocalDate.of(2026, 12, 25)
        on(PoolAction.Said("no on Friday and buy milk"))
        wait(600)
        assertEquals(changed.map { if (it is LocalDate) day else it }, shown())
        assertEquals("Buy milk", model.spoken.value!!.cards[1].task.task.title)
        // left and taken back, it is still so
        on(PoolAction.SpokenClosed)
        undo()
        assertEquals(changed.map { if (it is LocalDate) day else it }, shown())
        on(PoolAction.SpokenAdded)
        assertEquals(listOf("Start from the suffix array", day, 2, s.thesis.id), s.task("Study the theory of computation").run { listOf(desc, this.day, prio, projectId) })
    }

    @Test fun whatIsTakenOffACardIsGone() = runTest {
        val s = PoolSample(ai = FakeAi { found(AiTask("Call the hall", evidence = "call the hall", day = LocalDate.of(2026, 12, 24), time = LocalTime.of(9, 0), reminders = listOf(Reminder.Before(30)), assignee = "Marta", space = 2, project = "Charity dinner")) })
        open(s)
        on(PoolAction.Said("call the hall"))
        wait(600)
        changes(0) { "Call the hall" }
        assertEquals(listOf(null, "", emptyList<Reminder>()), model.spoken.value!!.cards.single().task.task.run { listOf(day, time, reminders) })
        assertEquals(PoolTarget(s.club), model.spoken.value!!.cards.single().target)
        // emptied, it is still called something
        changes(0) { "" }
        on(PoolAction.SpokenAdded)
        assertEquals(listOf(s.club.id, null, ME), s.task("Call the hall").run { listOf(space, projectId, who) })
    }

    @Test fun aProjectOrAPersonWrittenOnACardTakesItWhereTheyAre() = runTest {
        val s = PoolSample()
        open(s)
        on(PoolAction.Went(PoolPlace(s.home.id, "house")))
        on(PoolAction.Said("Buy balloons, then write the notes, then call Anna"))
        assertEquals(List(3) { PoolTarget(s.home, "house") }, model.spoken.value!!.cards.map { it.target })
        changes(0) { it.replace("#house", "@Marta") }
        changes(1) { it.replace("#house", "#thesis") }
        // out of its project, it isn't in the one looked at either
        changes(2) { it.replace("#house", "") }
        assertEquals(listOf(PoolTarget(s.club), PoolTarget(s.uni, "Thesis"), PoolTarget(s.home)), model.spoken.value!!.cards.map { it.target })
        // a new one is made where the task is
        changes(2) { "$it #Phone-calls" }
        assertEquals(PoolTarget(s.home, "Phone-calls", fresh = true), model.spoken.value!!.cards[2].target)
        on(PoolAction.SpokenAdded)
        assertEquals(listOf(s.club.id, "Marta"), s.task("Buy balloons").run { listOf(space, who) })
        assertEquals(s.thesis.id, s.task("Write the notes").projectId)
    }

    /** University and Rotaract both have a project called "Events". */
    private fun twoOfOneName(ai: AiProvider?) = PoolSample(ai = ai).apply {
        projects.projects.value += listOf(Project(ProjectId("uni-events"), uni.id, "Events"), Project(ProjectId("club-events"), club.id, "Events"))
    }

    @Test fun ofTwoProjectsOfOneNameItIsTheOneOfTheSpace() = runTest {
        fun event(title: String, space: Int?, who: String? = null) = AiTask(title, evidence = title, space = space, project = "Events", assignee = who)
        val s = twoOfOneName(FakeAi { found(event("Book the aula magna", 1), event("Call the sponsors", 2), event("Print the badges", null), event("Order the flowers", null, "Marta")) })
        open(s)
        on(PoolAction.Said("book the aula magna call the sponsors print the badges and Marta orders the flowers"))
        wait(600)
        fun spaces() = model.spoken.value!!.cards.map { c -> assertEquals("Events" to false, c.target.name to c.target.fresh); c.target.space }
        // with no space understood it goes where only the user sees it, unless who it is for says more
        assertEquals(listOf(s.uni, s.club, s.uni, s.club), spaces())
        // a tap moves it to the other one, still in the project of that name
        on(PoolAction.SpokenSpacePicked(card(2), s.club.id))
        assertEquals(listOf(s.uni, s.club, s.club, s.club), spaces())
        // and so does who it is for; the words alone move nothing
        changes(0) { "$it @Marta" }
        changes(1) { it.replace("sponsors", "sponsor") }
        assertEquals(listOf(s.club, s.club, s.club, s.club), spaces())
        on(PoolAction.SpokenSpacePicked(card(1), s.uni.id))
        on(PoolAction.SpokenAdded)
        assertEquals(listOf("club-events", "uni-events", "club-events", "club-events"), listOf("Book the aula magna", "Call the sponsor", "Print the badges", "Order the flowers").map { s.task(it).projectId?.value })
        assertEquals("none was made", 2, s.projects.projects.value.count { it.name == "Events" })
    }

    @Test fun ofTwoProjectsOfOneNameItIsTheOneLookedAt() = runTest {
        val s = twoOfOneName(FakeAi { found(AiTask("Print the badges", evidence = "print the badges", project = "Events")) })
        open(s)
        on(PoolAction.Went(PoolPlace(s.club.id)))
        on(PoolAction.Said("print the badges"))
        wait(600)
        assertEquals(PoolTarget(s.club, "Events"), model.spoken.value!!.cards.single().target)
        // in a space with none of that name it is in no project, and none is made
        on(PoolAction.SpokenSpacePicked(card(0), s.home.id))
        assertEquals(PoolTarget(s.home), model.spoken.value!!.cards.single().target)
    }

    @Test fun withoutTheAiAProjectOfTwoSpacesGoesWhereOnlyTheUserSeesIt() = runTest {
        val s = twoOfOneName(null)
        open(s)
        on(PoolAction.Said("print the badges project events, then call the sponsors project events assign to Marta"))
        assertEquals(listOf(PoolTarget(s.uni, "Events"), PoolTarget(s.club, "Events")), model.spoken.value!!.cards.map { it.target })
    }

    @Test fun whatIsDoneToOneOfTwoSaidInTheSameWordsIsNotDoneToTheOther() = runTest {
        val s = PoolSample(ai = FakeAi { found(AiTask("Buy milk", evidence = "milk and eggs"), AiTask("Buy eggs", evidence = "milk and eggs"), AiTask("Buy bread", evidence = "milk and eggs")) })
        open(s)
        on(PoolAction.Said("milk and eggs"))
        wait(600)
        on(PoolAction.SpokenSpacePicked(card(1), s.club.id))
        changes(0) { "Get oat milk" }
        on(PoolAction.SpokenDropped(card(2)))
        on(PoolAction.Said("that is all"))
        wait(600)
        assertEquals(listOf("Get oat milk" to s.home, "Buy eggs" to s.club), model.spoken.value!!.cards.map { it.task.task.title to it.target.space })
    }

    @Test fun theOnlyOneLeftOutWhileTheRestIsReadDoesntEndIt() = runTest {
        val ai = FakeAi { r -> found(*listOfNotNull(AiTask("Buy milk", evidence = "buy milk"), AiTask("Call Anna", evidence = "call Anna").takeIf { "Anna" in r.text }).toTypedArray()) }
        open(PoolSample(ai = ai))
        on(PoolAction.Hearing("buy milk"))
        wait(1600)
        on(PoolAction.Said("buy milk and call Anna"))
        on(PoolAction.SpokenDropped(card(0)))
        wait(600)
        assertEquals(listOf("Call Anna"), model.spoken.value!!.cards.map { it.task.task.title })
    }

    @Test fun whatTheAiUnderstoodStaysWhenItCanNoLongerBeReached() = runTest {
        val ai = FakeAi { found(AiTask("Study for the exam", evidence = "study for the exam", space = 1)) }
        val s = PoolSample(ai = ai)
        open(s)
        on(PoolAction.Hearing("study for the exam"))
        wait(1600)
        ai.answers = { AiExtraction.Offline }
        on(PoolAction.Said("study for the exam, then buy milk tomorrow"))
        wait(600)
        val spoken = model.spoken.value!!
        assertEquals(AiExtraction.Offline, spoken.problem)
        assertEquals(listOf("Study for the exam" to s.uni, "Buy milk" to s.home), spoken.cards.map { it.task.task.title to it.target.space })
        assertEquals(s.today.plusDays(1), spoken.cards[1].task.task.day)
    }

    @Test fun anAnswerThatIsntOneIsAskedForAgainAndNoConnectionOnlyAtTheEnd() = runTest {
        var problem: AiExtraction? = AiExtraction.InvalidResponse
        val ai = FakeAi { problem ?: found(AiTask("Study for the exam", evidence = "study for the exam", space = 1)) }
        val s = PoolSample(ai = ai)
        open(s)
        on(PoolAction.Hearing("study for the exam"))
        wait(1600)
        // the rules read it meanwhile
        assertEquals(s.home, model.spoken.value!!.cards.single().target.space)
        problem = AiExtraction.Offline
        on(PoolAction.Hearing("study for the exam in"))
        wait(5000)
        assertEquals(2, ai.asked.size)
        on(PoolAction.Hearing("study for the exam in January"))
        wait(9000)
        assertEquals(2, ai.asked.size)
        problem = null
        on(PoolAction.Said("study for the exam in January"))
        wait(600)
        assertEquals(3, ai.asked.size)
        assertEquals(s.uni, model.spoken.value!!.cards.single().target.space)
        assertTrue(model.spoken.value!!.run { byAi && problem == null })
    }

    @Test fun theSpacePickedBeforeSpeakingIsTheOnlyOne() = runTest {
        val ai = FakeAi { found(AiTask("Study for the exam", evidence = "study for the exam")) }
        val s = PoolSample(ai = ai)
        open(s)
        on(PoolAction.LineSpacePicked(s.club.id))
        on(PoolAction.Said("study for the exam"))
        wait(600)
        assertEquals(listOf("Rotaract"), ai.asked.single().spaces!!.map { it.name })
        on(PoolAction.SpokenAdded)
        assertEquals(s.club.id, s.task("Study for the exam").space)
        assertEquals(null, state.picked)
    }

    @Test fun leavingWhatWasSaidCanBeTakenBack() = runTest {
        val s = PoolSample()
        open(s)
        on(PoolAction.Said("Water the plants, then call Anna, then buy milk"))
        on(PoolAction.SpokenDropped(card(0)))
        on(PoolAction.SpokenSpacePicked(card(0), s.uni.id))
        val before = model.spoken.value
        on(PoolAction.SpokenClosed)
        assertEquals(null, model.spoken.value)
        assertEquals("The 2 tasks weren’t added", messages.current.value?.text)
        undo()
        assertEquals(before, model.spoken.value)
        // it goes on as if it had never been left
        on(PoolAction.Said("book the hotel"))
        assertEquals(listOf("Call Anna" to s.uni, "Buy milk" to s.home, "Book the hotel" to s.home), model.spoken.value!!.cards.map { it.task.task.title to it.target.space })
        on(PoolAction.SpokenAdded)
        // left before it was read, it is not lost either
        on(PoolAction.Hearing("call the bank"))
        on(PoolAction.SpokenClosed)
        assertEquals("What you said wasn’t added", messages.current.value?.text)
        undo()
        assertEquals(listOf("Call the bank"), model.spoken.value!!.cards.map { it.task.task.title })
        assertFalse(model.spoken.value!!.reading)
    }

    @Test fun withNoTaskInItThereIsNothingToTakeBack() = runTest {
        open(PoolSample(ai = FakeAi { found() }))
        on(PoolAction.Said("ehm"))
        wait(600)
        assertEquals(emptyList<SpokenCard>(), model.spoken.value!!.cards)
        on(PoolAction.SpokenClosed)
        assertEquals(null, model.spoken.value)
        assertEquals(null, messages.current.value)
    }
}
