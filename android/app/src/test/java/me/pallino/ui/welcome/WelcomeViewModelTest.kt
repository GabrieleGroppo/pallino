package me.pallino.ui.welcome

import androidx.lifecycle.ViewModelStore
import me.pallino.data.*
import me.pallino.data.settings.AppSettings
import me.pallino.data.account.CloudAccount
import me.pallino.data.account.CloudError
import me.pallino.data.account.CloudProfile
import me.pallino.logic.account.SyncProfile
import me.pallino.ui.common.Messages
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
        val account = FakeAccountRepository()
        val model = WelcomeViewModel(
            tasks, FakeNoteRepository(), FakeSpaceRepository(listOf(Space("University", id = UNIVERSITY))), settings, transfer, messages, backgroundScope,
            account, SyncProfile(account, settings), "https://cloud.example",
        ).also { models.put("welcome", it) }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect {} }
        runCurrent()
        assertEquals("Ada", model.uiState.value.legacyName)
        assertTrue(model.uiState.value.hasOwnData)
        // a backup picked here is added at once: there is nothing to confirm it against
        val text = Backup.write(editor().apply { addTask(Task(tid(0), Spaces.first().id, "From the backup")) })
        model.onAction(WelcomeAction.FileImported("pallino-demo.json", text.toByteArray()))
        runCurrent()
        assertEquals(1, transfer.imported.size)
        assertEquals("1 task added", messages.current.value?.text)
        model.onAction(WelcomeAction.Started(" Ada ", " Lovelace "))
        runCurrent()
        assertEquals("Ada", settings.settings.value.firstName)
        assertEquals("Lovelace", settings.settings.value.lastName)
        assertTrue(settings.settings.value.hasUser)
        assertEquals(CloudAccount.SignedOut, account.account.value)
    }

    private fun TestScope.model(account: FakeAccountRepository, settings: FakeSettingsRepository): WelcomeViewModel =
        WelcomeViewModel(
            FakeTaskRepository(), FakeNoteRepository(), FakeSpaceRepository(), settings, FakeTransferRepository(),
            Messages(backgroundScope), backgroundScope, account, SyncProfile(account, settings), "https://cloud.example",
        ).also { models.put("welcome", it) }

    @Test fun signingInCompletesWelcomeWithTheCloudName() = runTest {
        val settings = FakeSettingsRepository()
        val account = FakeAccountRepository(CloudProfile("ada@example.com", "Ada", "Lovelace"))
        val model = model(account, settings)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect {} }
        runCurrent()
        assertEquals("https://cloud.example", model.uiState.value.defaultServer)
        assertNull(model.signIn("https://cloud.example", "ada@example.com", account.password))
        assertTrue(settings.settings.value.hasUser)
        assertEquals("Ada", settings.settings.value.firstName)
        assertEquals("Lovelace", settings.settings.value.lastName)
        assertTrue(account.account.value is CloudAccount.SignedIn)
    }

    @Test fun failedSignInKeepsWelcomeOpenAndCanBeRetried() = runTest {
        val settings = FakeSettingsRepository()
        val account = FakeAccountRepository(CloudProfile("ada@example.com", "Ada", "Lovelace"))
        val model = model(account, settings)
        assertEquals("Wrong email or password", model.signIn("https://cloud.example", "ada@example.com", "wrong"))
        account.failNext = CloudError.Unreachable
        assertEquals("The server can't be reached", model.signIn("https://cloud.example", "ada@example.com", account.password))
        assertFalse(settings.settings.value.hasUser)
        assertEquals(CloudAccount.SignedOut, account.account.value)
        assertNull(model.signIn("https://cloud.example", "ada@example.com", account.password))
        assertTrue(settings.settings.value.hasUser)
    }

    @Test fun aForgottenPasswordAsksForALinkAndKeepsWelcomeOpen() = runTest {
        val settings = FakeSettingsRepository()
        val account = FakeAccountRepository(CloudProfile("ada@example.com", "Ada", "Lovelace"))
        val model = model(account, settings)
        account.failNext = CloudError.Unreachable
        assertEquals("The server can't be reached", model.forgotPassword("https://cloud.example", "ada@example.com"))
        assertNull(model.forgotPassword("https://cloud.example", "ada@example.com"))
        assertEquals(listOf("ada@example.com"), account.linksAsked)
        assertFalse(settings.settings.value.hasUser)
        assertEquals(CloudAccount.SignedOut, account.account.value)
    }

    @Test fun registrationCompletesWelcomeAndFailureDoesNotSaveALocalProfile() = runTest {
        val settings = FakeSettingsRepository()
        val account = FakeAccountRepository()
        val model = model(account, settings)
        account.failNext = CloudError.EmailTaken
        assertNotNull(model.register("https://cloud.example", "ada@example.com", "Ada", "Lovelace", account.password))
        assertFalse(settings.settings.value.hasUser)
        assertNull(model.register("https://cloud.example", "ada@example.com", " Ada ", " Lovelace ", account.password))
        assertEquals("Ada", settings.settings.value.firstName)
        assertEquals("Lovelace", settings.settings.value.lastName)
        assertTrue(account.account.value is CloudAccount.SignedIn)
    }

    @Test fun blankOfflineNameDoesNotCompleteWelcome() = runTest {
        val settings = FakeSettingsRepository()
        val model = model(FakeAccountRepository(), settings)
        model.onAction(WelcomeAction.Started("   ", "Lovelace"))
        runCurrent()
        assertFalse(settings.settings.value.hasUser)
    }
}
