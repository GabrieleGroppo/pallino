package me.pallino.ui.profile

import me.pallino.data.FakeCalendarRepository
import me.pallino.data.calendar.CalendarId
import me.pallino.data.calendar.PhoneCalendar
import androidx.lifecycle.ViewModelStore
import me.pallino.data.*
import me.pallino.data.account.CloudAccount
import me.pallino.data.account.CloudError
import me.pallino.data.account.CloudProfile
import me.pallino.data.ai.AiKeyRepository
import me.pallino.data.ai.CloudAi
import me.pallino.data.ai.SaveAiKeyResult
import me.pallino.data.ai.SavedAiKey
import me.pallino.data.settings.AppSettings
import me.pallino.logic.account.SyncProfile
import me.pallino.ui.common.Messages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Robolectric for org.json, which backups are read with. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProfileViewModelTest {
    private val models = ViewModelStore()
    @Before fun setMain() { Dispatchers.setMain(StandardTestDispatcher()) }
    @After fun cleanUp() { models.clear(); Dispatchers.resetMain() }

    private class Repositories {
        val tasks = FakeTaskRepository(listOf(Task(tid(1), UNIVERSITY, "Read thesis"), Task(tid(2), PERSONAL, "Call Luca", done = true)))
        val notes = FakeNoteRepository(listOf(Note(NoteId("a"), UNIVERSITY, "Thesis", "")))
        val spaces = FakeSpaceRepository(listOf(Space("University", id = UNIVERSITY), Space("Personal", id = PERSONAL)))
        val projects = FakeProjectRepository(listOf(Project(ProjectId("p"), UNIVERSITY, "Thesis")))
        val places = FakePlaceRepository()
        val trash = FakeTrashRepository()
        val settings = FakeSettingsRepository().apply { settings.value = AppSettings(firstName = "Ada", currentSpace = PERSONAL) }
        val transfer = FakeTransferRepository()
        val account = FakeAccountRepository(CloudProfile("ada@example.com", "Ada", "Lovelace"))
    }

    private class FakeAiKeys(var answer: SaveAiKeyResult = SaveAiKeyResult.Saved) : AiKeyRepository {
        val keys = MutableStateFlow<Map<CloudAi, SavedAiKey>>(emptyMap())
        override fun observeKeys() = keys
        override suspend fun save(service: CloudAi, key: String) =
            answer.also { if (it == SaveAiKeyResult.Saved) keys.value += service to SavedAiKey(key.takeLast(4)) }
        override suspend fun remove(service: CloudAi) { keys.value -= service }
    }

    private lateinit var messages: Messages

    private fun TestScope.model(r: Repositories, aiKeys: AiKeyRepository? = null, calendars: FakeCalendarRepository? = null): ProfileViewModel {
        messages = Messages(backgroundScope)
        val model = ProfileViewModel(
            r.tasks, r.notes, r.spaces, r.projects, r.places, r.trash, r.settings, r.transfer, messages, backgroundScope, r.account,
            SyncProfile(r.account, r.settings), "http://10.0.2.2:8080", aiKeys = aiKeys, calendars = calendars,
        )
        models.put("profile", model)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect {} }
        runCurrent()
        return model
    }

    @Test fun anAiKeyIsSavedOnlyWhenItsServiceTakesItAndShowsOnlyItsEnding() = runTest {
        val keys = FakeAiKeys(SaveAiKeyResult.Rejected)
        val model = model(Repositories(), keys)
        assertTrue(model.uiState.value.aiKeys.isEmpty())
        assertEquals("Google didn't accept this key", model.saveAiKey(CloudAi.Google, "wrong"))
        assertEquals("Mistral didn't accept this key", model.saveAiKey(CloudAi.Mistral, "wrong"))
        assertTrue(model.uiState.value.aiKeys.isEmpty())
        keys.answer = SaveAiKeyResult.Saved
        assertNull(model.saveAiKey(CloudAi.Google, "AIzaSyExample1234"))
        runCurrent()
        assertEquals("Google AI Studio key saved", messages.current.value?.text)
        assertNull(model.saveAiKey(CloudAi.Mistral, "mistralExample5678"))
        runCurrent()
        assertEquals("Mistral API key saved", messages.current.value?.text)
        assertEquals(mapOf(CloudAi.Google to SavedAiKey("1234"), CloudAi.Mistral to SavedAiKey("5678")), model.uiState.value.aiKeys)
        // each goes alone
        model.onAction(ProfileAction.AiKeyRemoved(CloudAi.Google)); runCurrent()
        assertEquals(mapOf(CloudAi.Mistral to SavedAiKey("5678")), model.uiState.value.aiKeys)
    }

    @Test fun newSpaceIsOffWithFiveSpaces() = runTest {
        val r = Repositories()
        val model = model(r)
        assertTrue(model.uiState.value.canAddSpace)
        (3..me.pallino.data.spaces.MAX_SPACES).forEach { r.spaces.add("Space $it", 0) }
        runCurrent()
        assertFalse(model.uiState.value.canAddSpace)
    }

    private fun backup(): Backup.Contents {
        val store = editor().apply { addTask(Task(tid(0), Spaces.first().id, "From the backup")) }
        return Backup.read(Backup.write(store))
    }

    @Test fun countsSpacesAndChangesPreferences() = runTest {
        val r = Repositories()
        val model = model(r)
        val state = model.uiState.value
        assertEquals(1, state.openTasks)
        assertEquals(1, state.doneTasks)
        assertEquals(SpaceCounts(openTasks = 1, notes = 1, projects = 1), state.counts[UNIVERSITY])
        model.onAction(ProfileAction.Settings { it.copy(theme = ThemeMode.Dark, lastName = "Lovelace") })
        runCurrent()
        assertEquals(ThemeMode.Dark, model.uiState.value.settings.theme)
        assertEquals("AL", model.uiState.value.settings.initials)
    }

    @Test fun aPlaceAlreadyThereIsSaid() = runTest {
        val model = model(Repositories())
        model.onAction(ProfileAction.PlaceAdded(" Library "))
        runCurrent()
        model.onAction(ProfileAction.PlaceAdded("library"))
        runCurrent()
        assertEquals(listOf("Library"), model.uiState.value.places.map { it.name })
        assertEquals("“library” is already there", messages.current.value?.text)
    }

    @Test fun anImportedBackupWaitsToBeConfirmedThenIsAdded() = runTest {
        val r = Repositories()
        val model = model(r)
        val text = Backup.write(editor().apply { addTask(Task(tid(0), Spaces.first().id, "From the backup")) })
        model.onAction(ProfileAction.FileImported("pallino-backup.json", text.toByteArray()))
        runCurrent()
        val pending = model.uiState.value.pendingBackup!!
        assertFalse(pending.restoring)
        assertTrue(r.transfer.imported.isEmpty())
        model.onAction(ProfileAction.BackupConfirmed)
        runCurrent()
        assertNull(model.uiState.value.pendingBackup)
        assertEquals(1, r.transfer.imported.size)
        assertEquals("1 task added", messages.current.value?.text)
    }

    @Test fun notesGoToAddsSpaceAtOnceAndOtherFilesAreRefused() = runTest {
        val r = Repositories()
        val model = model(r)
        model.onAction(ProfileAction.FileImported("shopping-list.md", "# Shopping list\n\n- [ ] milk".toByteArray()))
        runCurrent()
        assertEquals(PERSONAL, r.transfer.notes.single().first)
        assertEquals("Note imported into Personal", messages.current.value?.text)
        model.onAction(ProfileAction.FileImported("photo.jpg", byteArrayOf(-1, -40, -1, -32)))
        runCurrent()
        assertEquals(1, r.transfer.notes.size)
        assertEquals("Pick a Pallino backup (.json), a note (.md or .pallino) or a zip of notes", messages.current.value?.text)
    }

    @Test fun anAutomaticBackupReplacesEverything() = runTest {
        val r = Repositories()
        val model = model(r)
        model.onAction(ProfileAction.AutoBackupPicked(backup()))
        runCurrent()
        assertTrue(model.uiState.value.pendingBackup!!.restoring)
        model.onAction(ProfileAction.BackupConfirmed)
        runCurrent()
        assertEquals(1, r.transfer.restored.size)
        assertTrue(r.transfer.imported.isEmpty())
        assertEquals("Backup restored", messages.current.value?.text)
    }

    @Test fun aRestoredTrashEntryIsSaid() = runTest {
        val r = Repositories()
        val model = model(r)
        model.onAction(ProfileAction.TrashRestored(7))
        runCurrent()
        assertEquals(listOf(7L), r.trash.restored)
        assertEquals("Put back", messages.current.value?.text)
    }

    @Test fun pallinoCloudSignsInTakesTheAccountsNameAndSignsOut() = runTest {
        val r = Repositories()
        val model = model(r)
        assertEquals("http://10.0.2.2:8080", model.uiState.value.defaultServer)
        assertEquals("Wrong email or password", model.signIn("http://10.0.2.2:8080", "ada@example.com", "wrong"))
        r.account.failNext = CloudError.Unreachable
        assertEquals("The server can't be reached", model.signIn("http://10.0.2.2:8080", "ada@example.com", r.account.password))
        assertNull(model.signIn("http://10.0.2.2:8080", "ada@example.com", r.account.password))
        runCurrent()
        assertTrue(model.uiState.value.cloud is CloudAccount.SignedIn)
        // the profile on the phone takes the account's
        assertEquals("Lovelace", r.settings.settings.value.lastName)
        assertEquals("Signed in to Pallino Cloud: your profile is in step", messages.current.value?.text)
        model.onAction(ProfileAction.CloudTurnedOff)
        runCurrent()
        assertEquals(CloudAccount.SignedOut, model.uiState.value.cloud)
        assertEquals("Lovelace", r.settings.settings.value.lastName) // the profile stays on the phone
        assertEquals("Signed out of Pallino Cloud", messages.current.value?.text)
    }

    @Test fun makingAnAccountUsesTheNameGiven() = runTest {
        val r = Repositories().apply { account.onServer = null }
        val model = model(r)
        assertNull(model.register("http://10.0.2.2:8080", "grace@example.com", "Grace", "Hopper", "a passphrase long enough"))
        runCurrent()
        assertEquals(listOf("Grace", "Hopper"), r.settings.settings.value.let { listOf(it.firstName, it.lastName) })
        assertEquals("grace@example.com", (model.uiState.value.cloud as CloudAccount.SignedIn).profile.email)
    }

    @Test fun erasingThisPhoneSignsOutAndLeavesTheCloudAccount() = runTest {
        val r = Repositories()
        val model = model(r)
        model.signIn("http://10.0.2.2:8080", "ada@example.com", r.account.password)
        runCurrent()
        model.onAction(ProfileAction.EraseAll)
        runCurrent()
        assertTrue(r.transfer.erased)
        assertEquals(CloudAccount.SignedOut, model.uiState.value.cloud)
        // the account is still there: signing in again works
        assertNotNull(r.account.onServer)
        assertNull(model.signIn("http://10.0.2.2:8080", "ada@example.com", r.account.password))
    }

    @Test fun deletingTheCloudAccountKeepsThePhonesData() = runTest {
        val r = Repositories()
        val model = model(r)
        model.signIn("http://10.0.2.2:8080", "ada@example.com", r.account.password)
        runCurrent()
        assertEquals("Wrong password", model.deleteCloudAccount("not the password"))
        assertTrue(model.uiState.value.cloud is CloudAccount.SignedIn)
        r.account.failNext = CloudError.Unreachable
        assertEquals("The server can't be reached", model.deleteCloudAccount(r.account.password))
        assertNull(model.deleteCloudAccount(r.account.password))
        runCurrent()
        assertEquals(CloudAccount.SignedOut, model.uiState.value.cloud)
        assertNull(r.account.onServer)
        assertEquals("Pallino Cloud account deleted. Everything stays on this phone", messages.current.value?.text)
        // the profile and the data stay
        assertEquals("Lovelace", r.settings.settings.value.lastName)
        assertEquals(2, model.uiState.value.spaces.size)
    }

    @Test fun theCalendarsOfThePhoneAreChosenForTimelineOnceAccessIsGiven() = runTest {
        // a build without them: nothing to show
        assertFalse(model(Repositories()).uiState.value.calendarsAvailable)
        val work = PhoneCalendar(CalendarId("work"), "Work", "ada@example.com", 0)
        val calendars = FakeCalendarRepository(listOf(work), access = false)
        val r = Repositories()
        val model = model(r, calendars = calendars)
        var s = model.uiState.value
        assertTrue(s.calendarsAvailable)
        assertFalse(s.calendarAccess)
        assertTrue(s.phoneCalendars.isEmpty())
        // Android said yes
        calendars.access.value = true
        model.onAction(ProfileAction.CalendarAccessChecked); runCurrent()
        assertEquals(1, calendars.asked)
        s = model.uiState.value
        assertTrue(s.calendarAccess)
        assertEquals(listOf(work), s.phoneCalendars)
        model.onAction(ProfileAction.CalendarShown(work.id, true)); runCurrent()
        assertEquals(setOf(work.id), r.settings.settings.value.timelineCalendars)
        model.onAction(ProfileAction.CalendarShown(work.id, false)); runCurrent()
        assertTrue(r.settings.settings.value.timelineCalendars.isEmpty())
    }
}
