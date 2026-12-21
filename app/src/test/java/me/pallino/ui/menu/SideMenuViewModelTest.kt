package me.pallino.ui.menu

import androidx.lifecycle.ViewModelStore
import me.pallino.data.*
import me.pallino.data.settings.AppSettings
import me.pallino.logic.NO_PROJECT
import me.pallino.logic.NoteFilters
import me.pallino.logic.TaskFilters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SideMenuViewModelTest {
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
        val settings = FakeSettingsRepository().apply { settings.value = AppSettings(firstName = "Gabriele", lastName = "Groppo") }
    }

    private fun TestScope.model(r: Repositories): SideMenuViewModel {
        val model = SideMenuViewModel(r.tasks, r.notes, r.spaces, r.projects, r.settings, UnconfinedTestDispatcher(testScheduler))
        models.put("menu", model)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect {} }
        runCurrent()
        return model
    }

    /** Kept as the phone keeps them, across ViewModels: as after the app is closed. */
    private class Folds(var kept: Set<SpaceId> = emptySet()) : me.pallino.data.spaces.FoldedSpacesRepository {
        override suspend fun read() = kept
        override suspend fun write(folded: Set<SpaceId>) { kept = folded }
    }

    @Test fun theSpacesFoldedAwayStaySoTheNextTimeTheAppOpens() = runTest {
        val r = Repositories()
        val folds = Folds()
        fun TestScope.open() = SideMenuViewModel(r.tasks, r.notes, r.spaces, r.projects, r.settings, UnconfinedTestDispatcher(testScheduler), folds).also {
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { it.uiState.collect {} }
            runCurrent()
        }
        val menu = open()
        assertTrue(menu.uiState.value.folded.isEmpty())
        menu.onAction(SideMenuAction.Folded(UNIVERSITY, folded = true))
        menu.onAction(SideMenuAction.Folded(PERSONAL, folded = true))
        menu.onAction(SideMenuAction.Folded(PERSONAL, folded = false))
        runCurrent()
        assertEquals(setOf(UNIVERSITY), menu.uiState.value.folded)
        assertEquals(setOf(UNIVERSITY), folds.kept)
        // the app opened again: the menu as it was left; a space gone since is forgotten at the next fold
        assertEquals(setOf(UNIVERSITY), open().uiState.value.folded)
        folds.kept = setOf(UNIVERSITY, SpaceId("gone"))
        val again = open()
        again.onAction(SideMenuAction.Folded(PERSONAL, folded = true))
        runCurrent()
        assertEquals(setOf(UNIVERSITY, PERSONAL), folds.kept)
    }

    @Test fun theSheetBehindTheLogoCountsEverythingOnTheDevice() = runTest {
        val counts = model(Repositories()).uiState.value.counts
        assertEquals(DataCounts(openTasks = 6, doneTasks = 1, notes = 3, archived = 1, templates = 1, spaces = 2, projects = 3), counts)
    }

    @Test fun eachSpaceItsInboxAndItsProjectsCountTheOpenTasksAndTheNotes() = runTest {
        val state = model(Repositories()).uiState.value
        assertFalse(state.isLoading)
        // done tasks, archived notes and templates don't count
        assertEquals(MenuCount(tasks = 6, notes = 3), state.all)
        val (university, personal) = state.spaces
        assertEquals("University", university.space.name)
        assertEquals(MenuCount(tasks = 4, notes = 2), university.count)
        assertEquals(MenuCount(tasks = 1, notes = 1), university.inbox)
        assertEquals(listOf("Thesis" to MenuCount(2, 1), "Exams" to MenuCount(1, 0)), university.projects.map { it.project.name to it.count })
        assertEquals(MenuCount(tasks = 2, notes = 1), personal.count)
        assertEquals(MenuCount(tasks = 1, notes = 1), personal.inbox)
        assertEquals(1, personal.projects.single().count.of(MenuSection.Tasks))
        assertEquals("Gabriele Groppo", state.name)
        assertEquals("GG", state.initials)
    }

    @Test fun pickingAProjectShowsItsSpaceAndItInTasksAndNotes() = runTest {
        val r = Repositories()
        val model = model(r)
        model.onAction(SideMenuAction.Picked(UNIVERSITY, exams.id.value))
        runCurrent()
        assertEquals(UNIVERSITY, r.settings.tasksPreferences.value.space)
        assertEquals("exams", r.settings.tasksPreferences.value.filters.project)
        assertEquals("exams", r.settings.notesPreferences.value.filters.project)
        val state = model.uiState.value
        assertEquals(UNIVERSITY, state.space)
        assertEquals("exams", state.project(MenuSection.Tasks))
        assertEquals("exams", state.project(MenuSection.Notes))

        // the Inbox: what is in no project of the space
        model.onAction(SideMenuAction.Picked(PERSONAL, NO_PROJECT))
        runCurrent()
        assertEquals(PERSONAL, model.uiState.value.space)
        assertEquals(NO_PROJECT, model.uiState.value.taskProject)

        // All spaces: no project
        model.onAction(SideMenuAction.Picked(null))
        runCurrent()
        assertNull(model.uiState.value.space)
        assertNull(model.uiState.value.taskProject)
        assertNull(model.uiState.value.noteProject)
    }

    @Test fun aProjectOfAnotherSpaceIsNoChoiceHere() = runTest {
        val r = Repositories()
        r.settings.tasksPreferences.value = r.settings.tasksPreferences.value.copy(space = PERSONAL, filters = TaskFilters(project = thesis.id.value))
        r.settings.notesPreferences.value = r.settings.notesPreferences.value.copy(space = PERSONAL, filters = NoteFilters(project = paperwork.id.value))
        val state = model(r).uiState.value
        assertEquals(PERSONAL, state.space)
        assertNull(state.taskProject)
        // Notes can have its own project, from its filters
        assertEquals("paperwork", state.noteProject)
    }

    @Test fun aSpaceDraggedOnSpacesTakesItsNewPlace() = runTest {
        val r = Repositories()
        val model = model(r)
        model.onAction(SideMenuAction.Moved(0, 1))
        runCurrent()
        assertEquals(listOf(PERSONAL, UNIVERSITY), model.uiState.value.spaces.map { it.space.id })
        // dropped where it was: nothing to keep
        model.onAction(SideMenuAction.Moved(1, 1))
        runCurrent()
        assertEquals(listOf(PERSONAL, UNIVERSITY), r.spaces.spaces.value.map { it.id })
    }
}
