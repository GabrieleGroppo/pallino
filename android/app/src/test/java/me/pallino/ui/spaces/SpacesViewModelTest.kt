package me.pallino.ui.spaces

import androidx.lifecycle.ViewModelStore
import me.pallino.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SpacesViewModelTest {
    private val models = ViewModelStore()
    @Before fun setMain() { Dispatchers.setMain(StandardTestDispatcher()) }
    @After fun cleanUp() { models.clear(); Dispatchers.resetMain() }

    private val thesis = Project(ProjectId("thesis"), UNIVERSITY, "Thesis")
    private val exams = Project(ProjectId("exams"), UNIVERSITY, "Exams")
    private val paperwork = Project(ProjectId("paperwork"), PERSONAL, "Paperwork")

    private inner class Repositories {
        val tasks = FakeTaskRepository(listOf(
            Task(tid(1), UNIVERSITY, "Draft chapter 2", projectId = thesis.id),
            Task(tid(2), UNIVERSITY, "Ask about datasets", projectId = thesis.id),
            Task(tid(3), UNIVERSITY, "Study for the midterm", projectId = exams.id),
            Task(tid(4), UNIVERSITY, "Old exam, done", projectId = exams.id, done = true),
            Task(tid(5), UNIVERSITY, "Return the books"),
            Task(tid(6), PERSONAL, "Renew the passport", projectId = paperwork.id),
            Task(tid(7), PERSONAL, "Call the dentist"),
        ))
        val notes = FakeNoteRepository(listOf(
            Note(NoteId("a"), UNIVERSITY, "Thesis ideas", "", projectId = thesis.id),
            Note(NoteId("b"), UNIVERSITY, "Midterm topics", ""),
            Note(NoteId("c"), UNIVERSITY, "Last year", "", archived = true),
            Note(NoteId("d"), UNIVERSITY, "Weekly report", "", type = NoteType.Template),
            Note(NoteId("e"), PERSONAL, "Groceries", ""),
        ))
        val spaces = FakeSpaceRepository(listOf(Space("University", id = UNIVERSITY), Space("Personal", 1, id = PERSONAL)))
        val projects = FakeProjectRepository(listOf(thesis, exams, paperwork))
    }

    private fun TestScope.model(r: Repositories): SpacesViewModel {
        val model = SpacesViewModel(r.tasks, r.notes, r.spaces, r.projects, UnconfinedTestDispatcher(testScheduler))
        models.put("spaces", model)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect {} }
        runCurrent()
        return model
    }

    @Test fun aboutCountsEverythingOnTheDevice() = runTest {
        val counts = model(Repositories()).uiState.value.counts
        assertEquals(DataCounts(openTasks = 6, doneTasks = 1, notes = 5, spaces = 2, projects = 3), counts)
    }

    @Test fun eachSpaceSaysItsOpenTasksAndItsProjects() = runTest {
        val state = model(Repositories()).uiState.value
        assertFalse(state.isLoading)
        // one that is done doesn't count
        assertEquals(listOf(Triple("University", 4, 2), Triple("Personal", 2, 1)), state.spaces.map { Triple(it.space.name, it.openTasks, it.projects) })
    }

    @Test fun aSpaceDraggedOnSpacesTakesItsNewPlace() = runTest {
        val r = Repositories()
        val model = model(r)
        model.onAction(SpacesAction.Moved(0, 1))
        runCurrent()
        assertEquals(listOf(PERSONAL, UNIVERSITY), model.uiState.value.spaces.map { it.space.id })
        // dropped where it was: nothing to keep
        model.onAction(SpacesAction.Moved(1, 1))
        runCurrent()
        assertEquals(listOf(PERSONAL, UNIVERSITY), r.spaces.spaces.value.map { it.id })
    }
}
