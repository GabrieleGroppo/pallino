package me.pallino.ui

import androidx.lifecycle.ViewModelStore
import me.pallino.data.*
import me.pallino.data.settings.AppSettings
import me.pallino.ui.common.Messages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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

    private val noon = LocalDateTime.of(2026, 11, 1, 12, 0)
    private val clock = Clock.fixed(noon.atZone(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault())

    @Test fun knowsTheUserTheThemeAndWhetherRemindersAreComing() = runTest {
        val tasks = FakeTaskRepository(listOf(Task(tid(1), UNIVERSITY, "Call Luca", reminders = listOf(Reminder.At(noon.plusHours(1))))))
        val settings = FakeSettingsRepository().apply { settings.value = AppSettings(firstName = "Ada", theme = ThemeMode.Dark) }
        val model = AppViewModel(tasks, FakeNoteRepository(), settings, FakeTodayRepository(noon.toLocalDate()), Messages(backgroundScope), clock)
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
        // the pull down to Search, on until Profile turns it off
        assertTrue(state.pullForPath)
        settings.updateSettings { it.copy(pullForPath = false) }
        runCurrent()
        assertFalse(model.uiState.value.pullForPath)
    }

    @Test fun opensATaskOnlyWhileItIsThere() = runTest {
        val model = AppViewModel(
            FakeTaskRepository(listOf(Task(tid(1), UNIVERSITY, "Read thesis"))), FakeNoteRepository(), FakeSettingsRepository(), FakeTodayRepository(),
            Messages(backgroundScope), clock,
        ).also { models.put("app", it) }
        assertTrue(model.openTask(tid(1)))
        assertFalse(model.openTask(tid(2)))
    }
}
