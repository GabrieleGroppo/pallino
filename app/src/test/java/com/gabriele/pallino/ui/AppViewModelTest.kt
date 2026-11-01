package com.gabriele.pallino.ui

import androidx.lifecycle.ViewModelStore
import com.gabriele.pallino.data.*
import com.gabriele.pallino.data.meetings.MeetingRepository
import com.gabriele.pallino.data.settings.AppSettings
import com.gabriele.pallino.ui.common.Messages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.LocalDateTime
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModelTest {
    private val models = ViewModelStore()
    @Before fun setMain() { Dispatchers.setMain(StandardTestDispatcher()) }
    @After fun cleanUp() { models.clear(); Dispatchers.resetMain() }

    private class FakeMeetings(jobs: List<MeetingJob>) : MeetingRepository {
        val jobs = MutableStateFlow(jobs)
        override fun observeJobs() = jobs
        override suspend fun submit(space: SpaceId, heard: Int, pullTasks: Boolean, writeMinutes: Boolean) =
            MeetingJob("new", space, heard, pullTasks, writeMinutes).also { jobs.value += it }
        override suspend fun markReady(id: String) { jobs.value = jobs.value.map { if (it.id == id) it.copy(ready = true) else it } }
        override suspend fun dismiss(id: String) { jobs.value = jobs.value.filterNot { it.id == id } }
    }

    private val noon = LocalDateTime.of(2026, 11, 1, 12, 0)
    private val clock = Clock.fixed(noon.atZone(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault())

    @Test fun knowsTheUserTheThemeAndWhetherRemindersAreComing() = runTest {
        val tasks = FakeTaskRepository(listOf(Task(tid(1), UNIVERSITY, "Call Luca", reminders = listOf(Reminder.At(noon.plusHours(1))))))
        val settings = FakeSettingsRepository().apply { settings.value = AppSettings(firstName = "Ada", theme = ThemeMode.Dark) }
        val model = AppViewModel(tasks, FakeNoteRepository(), settings, FakeTodayRepository(noon.toLocalDate()), FakeMeetings(emptyList()), Messages(backgroundScope), clock)
            .also { models.put("app", it) }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect {} }
        runCurrent()
        val state = model.uiState.value
        assertTrue(state.hasUser)
        assertEquals(ThemeMode.Dark, state.theme)
        assertTrue(state.needsNotifications)
        tasks.tasks.value = tasks.tasks.value.map { it.copy(done = true) }
        runCurrent()
        assertFalse(model.uiState.value.needsNotifications)
    }

    @Test fun opensATaskOnlyWhileItIsThereAndMakesTemplates() = runTest {
        val notes = FakeNoteRepository(listOf(Note(NoteId("t"), UNIVERSITY, "Minutes", "Who:", type = NoteType.Template)))
        val messages = Messages(backgroundScope)
        val model = AppViewModel(
            FakeTaskRepository(listOf(Task(tid(1), UNIVERSITY, "Read thesis"))), notes, FakeSettingsRepository(), FakeTodayRepository(),
            FakeMeetings(emptyList()), messages, clock,
        ).also { models.put("app", it) }
        assertTrue(model.openTask(tid(1)))
        assertFalse(model.openTask(tid(2)))
        assertTrue(model.isTemplate(NoteId("t")))
        val made = model.newTemplate(PERSONAL)
        assertTrue(model.isTemplate(made))
        val note = model.useTemplate(NoteId("t"))!!
        assertFalse(model.isTemplate(note))
        assertEquals("Note created from template", messages.current.value?.text)
    }

    @Test fun aMeetingSentComesBackProcessed() = runTest {
        val meetings = FakeMeetings(listOf(MeetingJob("m", UNIVERSITY, 3, pullTasks = true, writeMinutes = true)))
        val messages = Messages(backgroundScope)
        AppViewModel(FakeTaskRepository(), FakeNoteRepository(), FakeSettingsRepository(), FakeTodayRepository(), meetings, messages, clock)
            .also { models.put("app", it) }
        advanceTimeBy(5_999)
        assertFalse(meetings.jobs.value.single().ready)
        advanceTimeBy(2); runCurrent()
        assertTrue(meetings.jobs.value.single().ready)
        assertEquals("Meeting processed: review it in Focus", messages.current.value?.text)
    }
}
