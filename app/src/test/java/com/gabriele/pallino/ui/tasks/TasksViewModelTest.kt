package com.gabriele.pallino.ui.tasks

import androidx.lifecycle.ViewModelStore
import com.gabriele.pallino.data.*
import com.gabriele.pallino.data.tasks.TaskStatus
import com.gabriele.pallino.logic.TaskFilters
import com.gabriele.pallino.logic.tasks.statusAt
import com.gabriele.pallino.ui.common.Celebrations
import com.gabriele.pallino.ui.common.Messages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class TasksViewModelTest {
    private val models = ViewModelStore()
    @Before fun setMain() { Dispatchers.setMain(StandardTestDispatcher()) }
    @After fun cleanUp() { models.clear(); Dispatchers.resetMain() }

    private val day = LocalDate.of(2026, 11, 3)

    private class Repositories(day: LocalDate) {
        val tasks = FakeTaskRepository(listOf(
            Task(tid(1), PERSONAL, "Revise chapter 3", day = day, time = "3:00 PM"),
            Task(tid(2), PERSONAL, "Buy stamps", day = day),
        ))
        val notes = FakeNoteRepository()
        val spaces = FakeSpaceRepository(listOf(Space("Personal", id = PERSONAL)))
        val projects = FakeProjectRepository()
        val settings = FakeSettingsRepository()
        val today = FakeTodayRepository(day, now = day.atTime(14, 58))
    }

    private lateinit var messages: Messages
    private val celebrations = Celebrations()

    private fun TestScope.model(r: Repositories): TasksViewModel {
        messages = Messages(backgroundScope)
        val model = TasksViewModel(r.tasks, r.notes, r.spaces, r.projects, r.settings, r.today, TaskCommands(r.tasks, messages, celebrations = celebrations))
        models.put("tasks", model)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect {} }
        runCurrent()
        return model
    }

    private fun TasksUiState.status(id: TaskId) = tasks.single { it.id == id }.statusAt(now)

    @Test fun aTaskGoesInProgressAsItsMinuteComes() = runTest {
        val r = Repositories(day)
        val model = model(r)
        assertEquals(TaskStatus.Todo, model.uiState.value.status(tid(1)))
        r.today.now.value = day.atTime(15, 0)
        runCurrent()
        assertEquals(TaskStatus.InProgress, model.uiState.value.status(tid(1)))
        assertEquals(TaskStatus.Todo, model.uiState.value.status(tid(2))) // a day alone: by hand only
        // the Status filter follows the clock
        r.settings.setTaskFilters(TaskFilters(status = TaskStatus.InProgress))
        runCurrent()
        assertEquals(listOf(tid(1)), model.uiState.value.visible.map { it.id })
    }

    @Test fun startingByHandAndBackWithUndo() = runTest {
        val r = Repositories(day)
        val model = model(r)
        model.onAction(TasksAction.StartToggled(tid(2)))
        runCurrent()
        assertTrue(r.tasks.tasks.value.single { it.id == tid(2) }.started)
        assertEquals("“Buy stamps” in progress", messages.current.value?.text)
        model.onAction(TasksAction.StartToggled(tid(2)))
        runCurrent()
        assertFalse(r.tasks.tasks.value.single { it.id == tid(2) }.started)
        assertEquals("“Buy stamps”: to do", messages.current.value?.text)
    }

    @Test fun oneInProgressByItsTimeStaysSo() = runTest {
        val r = Repositories(day)
        r.today.now.value = day.atTime(16, 0)
        val model = model(r)
        model.onAction(TasksAction.StartToggled(tid(1)))
        runCurrent()
        assertFalse(r.tasks.tasks.value.single { it.id == tid(1) }.started)
        assertEquals("“Revise chapter 3” is in progress since 3:00 PM", messages.current.value?.text)
        assertEquals(TaskStatus.InProgress, model.uiState.value.status(tid(1)))
    }

    @Test fun tickingATaskCelebratesAndUntickingItDoesNot() = runTest {
        val model = model(Repositories(day))
        model.onAction(TasksAction.Toggled(tid(2)))
        runCurrent()
        val first = celebrations.current.value
        assertNotNull(first)
        celebrations.shown(first!!.id)
        model.onAction(TasksAction.Toggled(tid(2)))
        runCurrent()
        assertNull(celebrations.current.value)
    }
}
