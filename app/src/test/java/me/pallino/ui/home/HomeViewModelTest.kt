package me.pallino.ui.home

import androidx.lifecycle.ViewModelStore
import me.pallino.data.*
import me.pallino.ui.common.Messages
import me.pallino.ui.tasks.TaskCommands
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
        ))
        val notes = FakeNoteRepository((1..7).map { n ->
            Note(NoteId("n$n"), UNIVERSITY, "Note $n", "Text $n", createdAt = Instant.parse("2026-11-0${n}T10:00:00Z"))
        } + Note(NoteId("old"), UNIVERSITY, "Archived", "", archived = true, createdAt = Instant.parse("2026-11-09T10:00:00Z")))
        val spaces = FakeSpaceRepository(listOf(Space("University", id = UNIVERSITY), Space("Personal", 1, id = PERSONAL)))
        val projects = FakeProjectRepository()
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
        assertEquals(listOf("Call the dentist", "Submit the assignment", "Chapters 6-7"), state.todayTasks.map { it.title })
        assertEquals(3, state.todayCount)
        // the newest first, not archived, at most five
        assertEquals(listOf("n7", "n6", "n5", "n4", "n3"), state.recent.map { it.id.value })
        assertEquals(day, state.today)
    }

    @Test fun aTaskTickedOnHomeIsDoneAndLeavesIt() = runTest {
        val r = Repositories()
        val model = model(r)
        model.onAction(HomeAction.Toggled(tid(2)))
        runCurrent()
        assertTrue(r.tasks.tasks.value.single { it.id == tid(2) }.done)
        assertEquals(listOf("Submit the assignment", "Chapters 6-7"), model.uiState.value.todayTasks.map { it.title })
    }
}
