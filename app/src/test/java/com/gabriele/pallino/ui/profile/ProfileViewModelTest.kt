package com.gabriele.pallino.ui.profile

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
    }

    private lateinit var messages: Messages

    private fun TestScope.model(r: Repositories): ProfileViewModel {
        messages = Messages(backgroundScope)
        val model = ProfileViewModel(r.tasks, r.notes, r.spaces, r.projects, r.places, r.trash, r.settings, r.transfer, messages, backgroundScope)
        models.put("profile", model)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect {} }
        runCurrent()
        return model
    }

    private fun backup(): Backup.Contents {
        val store = AppStore().apply { addTask(Task(tid(0), Spaces.first().id, "From the backup")) }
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
        model.onAction(ProfileAction.SpaceMoved(0, 1))
        runCurrent()
        assertEquals(ThemeMode.Dark, model.uiState.value.settings.theme)
        assertEquals("AL", model.uiState.value.settings.initials)
        assertEquals(listOf(PERSONAL, UNIVERSITY), model.uiState.value.spaces.map { it.id })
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
        val text = Backup.write(AppStore().apply { addTask(Task(tid(0), Spaces.first().id, "From the backup")) })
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
        assertEquals(1, model.uiState.value.restored)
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
}
