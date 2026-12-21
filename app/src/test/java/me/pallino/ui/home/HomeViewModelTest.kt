package me.pallino.ui.home

import androidx.lifecycle.ViewModelStore
import me.pallino.data.*
import me.pallino.data.settings.AppSettings
import me.pallino.data.settings.HomeSection
import me.pallino.data.settings.HomeShortcut
import me.pallino.logic.DayFilter
import me.pallino.logic.NoteContent
import me.pallino.logic.NoteFilters
import me.pallino.logic.TaskFilters
import me.pallino.ui.common.Messages
import me.pallino.ui.tasks.TaskCommands
import me.pallino.ui.workspace.PathTarget
import me.pallino.ui.workspace.WorkspaceSection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
    private val models = ViewModelStore()
    @Before fun setMain() { Dispatchers.setMain(StandardTestDispatcher()) }
    @After fun cleanUp() { models.clear(); Dispatchers.resetMain() }

    private val day = LocalDate.of(2026, 11, 4)

    private inner class Repositories {
        val tasks = FakeTaskRepository(listOf(
            Task(tid(1), UNIVERSITY, "Submit the assignment", day = day, time = "9:00 PM"),
            Task(tid(2), PERSONAL, "Call the dentist", day = day, time = "5:30 PM"),
            Task(tid(3), UNIVERSITY, "Chapters 6-7", deadline = day),
            Task(tid(4), UNIVERSITY, "Done already", day = day, done = true),
            Task(tid(5), PERSONAL, "Tomorrow's", day = day.plusDays(1)),
            Task(tid(6), PERSONAL, "Late", day = day.minusDays(1)),
            Task(tid(7), PERSONAL, "Later still", deadline = day.minusDays(5)),
            Task(tid(8), PERSONAL, "In a month", day = day.plusDays(30)),
        ))
        val notes = FakeNoteRepository((1..7).map { n ->
            Note(NoteId("n$n"), UNIVERSITY, "Note $n", if (n == 2) "- [ ] To do" else "Text $n", createdAt = Instant.parse("2026-11-0${n}T10:00:00Z"))
        } + Note(NoteId("old"), UNIVERSITY, "Archived", "", archived = true, createdAt = Instant.parse("2026-11-09T10:00:00Z")))
        val spaces = FakeSpaceRepository(listOf(Space("University", id = UNIVERSITY), Space("Personal", 1, id = PERSONAL)))
        val projects = FakeProjectRepository(listOf(Project(ProjectId("thesis"), UNIVERSITY, "Thesis")))
        val settings = FakeSettingsRepository()
        val today = FakeTodayRepository(day)
    }

    private fun TestScope.model(r: Repositories): HomeViewModel {
        val model = HomeViewModel(
            r.tasks, r.notes, r.spaces, r.projects, r.settings, r.today, TaskCommands(r.tasks, Messages(backgroundScope)),
            UnconfinedTestDispatcher(testScheduler),
        )
        models.put("home", model)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect {} }
        runCurrent()
        return model
    }

    @Test fun todayIsTheOpenTasksOfTheDayByTimeAndTheNotesWrittenLast() = runTest {
        val state = model(Repositories()).uiState.value
        // the day's or the deadline's, open only; the ones with a time first, by it
        assertEquals(listOf("Call the dentist", "Submit the assignment", "Chapters 6-7"), state.due.tasks.map { it.title })
        assertEquals(3, state.due.count)
        // the newest first, not archived, at most three
        assertEquals(listOf("n7", "n6", "n5"), state.recent.map { it.id.value })
        assertEquals(day, state.today)
    }

    @Test fun whatIsLateIsApartFromTodayAndFromWhatComesUp() = runTest {
        val state = model(Repositories()).uiState.value
        assertEquals(listOf("Later still", "Late"), state.overdue.tasks.map { it.title })
        assertEquals(listOf("Tomorrow's"), state.next.tasks.map { it.title })
        assertEquals(listOf("n2"), state.unfinished.map { it.id.value })
    }

    @Test fun theUserPicksTheSectionsAndTheyAreKept() = runTest {
        val r = Repositories()
        val model = model(r)
        assertEquals(HomeSection.Default, model.uiState.value.sections)
        model.onAction(HomeAction.SectionShown(HomeSection.Next, false))
        model.onAction(HomeAction.SectionShown(HomeSection.Unfinished, true))
        runCurrent()
        val chosen = listOf(HomeSection.Shortcuts, HomeSection.Overdue, HomeSection.Today, HomeSection.Recent, HomeSection.Unfinished)
        assertEquals(chosen, model.uiState.value.sections)
        assertEquals(chosen, r.settings.settings.value.homeSections)
        // as saved: never chosen is the default, none is a choice
        assertEquals(chosen, HomeSection.read(HomeSection.encode(chosen)))
        assertEquals(HomeSection.Default, HomeSection.read(null))
        assertEquals(emptyList<HomeSection>(), HomeSection.read(HomeSection.encode(emptyList())))
    }

    @Test fun theSectionsAreInTheOrderOfTheUser() = runTest {
        val r = Repositories()
        val model = model(r)
        model.onAction(HomeAction.SectionMoved(from = 4, to = 0))
        runCurrent()
        val order = listOf(HomeSection.Recent, HomeSection.Shortcuts, HomeSection.Overdue, HomeSection.Today, HomeSection.Next)
        assertEquals(order, model.uiState.value.sections)
        assertEquals(order, HomeSection.read(HomeSection.encode(order)))
        // taken off and put back, one is where it was
        model.onAction(HomeAction.SectionShown(HomeSection.Overdue, false))
        model.onAction(HomeAction.SectionShown(HomeSection.Overdue, true))
        runCurrent()
        assertEquals(order, model.uiState.value.sections)
    }

    @Test fun theNotesAndFoldersOpenedOftenAreShortcutsInTheOrderOfTheUser() = runTest {
        val r = Repositories()
        r.settings.settings.value = AppSettings(homeSections = listOf(HomeSection.Today))
        val model = model(r)
        val note = HomeShortcut.Note(NoteId("n3"))
        val thesis = HomeShortcut.Project(ProjectId("thesis"), notes = false)
        val gone = HomeShortcut.Note(NoteId("deleted"))
        listOf(note, gone, thesis).forEach { model.onAction(HomeAction.ShortcutKept(it, true)) }
        runCurrent()
        // one added is seen: Home shows them from then on
        assertEquals(listOf(HomeSection.Shortcuts, HomeSection.Today), model.uiState.value.sections)
        assertEquals(listOf("Note 3" to "notes/University/Loose", "Thesis" to "tasks/University"), model.uiState.value.shortcuts.map { it.name to it.where })
        assertEquals(PathTarget.Overview(WorkspaceSection.Tasks, UNIVERSITY, "thesis"), model.uiState.value.shortcuts.last().folder)
        // moved among those shown; the one to a note that isn't there now stays, for when it comes back
        model.onAction(HomeAction.ShortcutMoved(from = 1, to = 0))
        runCurrent()
        assertEquals(listOf(thesis, note, gone), r.settings.settings.value.homeShortcuts)
        // a project moved to another space is still the same
        r.projects.projects.value = listOf(Project(ProjectId("thesis"), PERSONAL, "Thesis"))
        runCurrent()
        assertEquals("tasks/Personal", model.uiState.value.shortcuts.first().where)
        model.onAction(HomeAction.ShortcutKept(thesis, false))
        runCurrent()
        assertEquals(listOf("Note 3"), model.uiState.value.shortcuts.map { it.name })
    }

    @Test fun aShortcutCanBeToAnyNoteOrFolderFoundByItsNameOrWhereItIs() = runTest {
        val choices = model(Repositories()).uiState.value.choices
        // not to what is archived
        assertEquals(emptyList<ShortcutUi>(), choices.matching("archived"))
        assertEquals(listOf("tasks/University", "notes/University"), choices.matching("the").filter { it.folder != null }.map { it.where })
        assertEquals(listOf("notes/Personal"), choices.matching("~/notes/personal/loose").map { it.where })
        assertEquals("n7", (choices.first().shortcut as HomeShortcut.Note).id.value)
    }

    @Test fun eachListShowsThreeAndLeadsToAllOfItFiltered() = runTest {
        val r = Repositories()
        r.tasks.tasks.value += (20..30).map { Task(tid(it), PERSONAL, "Late $it", day = day.minusDays(2)) }
        val model = model(r)
        assertEquals(3, model.uiState.value.overdue.tasks.size)
        assertEquals(13, model.uiState.value.overdue.count)
        fun asked(section: HomeSection) { model.onAction(HomeAction.AllAsked(section)); runCurrent() }
        asked(HomeSection.Overdue)
        val all = r.settings.tasksPreferences.value.filters
        assertEquals(TaskFilters(day = DayFilter.Overdue), all)
        assertEquals(13, r.tasks.tasks.value.count { all.matches(it, day) })
        asked(HomeSection.Today)
        assertEquals(DayFilter.Today, r.settings.tasksPreferences.value.filters.day)
        asked(HomeSection.Next)
        assertEquals(DayFilter.Week, r.settings.tasksPreferences.value.filters.day)
        asked(HomeSection.Unfinished)
        assertEquals(NoteFilters(content = NoteContent.Open), r.settings.notesPreferences.value.filters)
        asked(HomeSection.Recent)
        assertEquals(NoteFilters(), r.settings.notesPreferences.value.filters)
        // a shortcut's folder has all that is in it, whatever was asked before
        model.onAction(HomeAction.FolderAsked(PathTarget.Overview(WorkspaceSection.Tasks, UNIVERSITY, "thesis")))
        runCurrent()
        assertEquals(TaskFilters(project = "thesis"), r.settings.tasksPreferences.value.filters)
    }

    @Test fun aTaskTickedOnHomeIsDoneAndLeavesIt() = runTest {
        val r = Repositories()
        val model = model(r)
        model.onAction(HomeAction.Toggled(tid(2)))
        runCurrent()
        assertTrue(r.tasks.tasks.value.single { it.id == tid(2) }.done)
        assertEquals(listOf("Submit the assignment", "Chapters 6-7"), model.uiState.value.due.tasks.map { it.title })
    }
}
