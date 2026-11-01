package com.gabriele.pallino.ui.welcome

import androidx.lifecycle.ViewModelStore
import com.gabriele.pallino.data.*
import com.gabriele.pallino.data.settings.AppSettings
import com.gabriele.pallino.ui.common.Messages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WelcomeViewModelTest {
    private val models = ViewModelStore()
    @Before fun setMain() { Dispatchers.setMain(StandardTestDispatcher()) }
    @After fun cleanUp() { models.clear(); Dispatchers.resetMain() }

    @Test fun startsWithTheOldNameAndSavesWhoTheUserIs() = runTest {
        val tasks = FakeTaskRepository(listOf(Task(tid(1), UNIVERSITY, "Read thesis")))
        val settings = FakeSettingsRepository().apply { this.settings.value = AppSettings(legacyName = "Ada") }
        val transfer = FakeTransferRepository()
        val messages = Messages(backgroundScope)
        val model = WelcomeViewModel(
            tasks, FakeNoteRepository(), FakeSpaceRepository(listOf(Space("University", id = UNIVERSITY))), settings, transfer, messages, backgroundScope,
        ).also { models.put("welcome", it) }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect {} }
        runCurrent()
        assertEquals("Ada", model.uiState.value.legacyName)
        assertTrue(model.uiState.value.hasOwnData)
        // a backup picked here is added at once: there is nothing to confirm it against
        val text = Backup.write(AppStore().apply { addTask(Task(tid(0), Spaces.first().id, "From the backup")) })
        model.onAction(WelcomeAction.FileImported("pallino-demo.json", text.toByteArray()))
        runCurrent()
        assertEquals(1, transfer.imported.size)
        assertEquals("1 task added", messages.current.value?.text)
        model.onAction(WelcomeAction.Started(" Ada ", " Lovelace "))
        runCurrent()
        assertEquals("Ada", settings.settings.value.firstName)
        assertEquals("Lovelace", settings.settings.value.lastName)
        assertTrue(settings.settings.value.hasUser)
    }
}
