package me.pallino.ui.notes

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import me.pallino.data.FakeNoteRepository
import me.pallino.data.FakeProjectRepository
import me.pallino.data.FakeSettingsRepository
import me.pallino.data.FakeSpaceRepository
import me.pallino.data.FakeTrashRepository
import me.pallino.data.Space
import me.pallino.data.SpaceId
import me.pallino.data.ai.AiEngine
import me.pallino.data.ai.AiExtraction
import me.pallino.data.ai.AiProvider
import me.pallino.data.ai.PhotoReading
import me.pallino.data.ai.TaskExtractionRequest
import me.pallino.logic.notes.ReadPhotoText
import me.pallino.ui.common.Messages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** Notes → ⋯ → Note from a photo: the text of the photo becomes a note of the space shown, or nothing and why. */
@OptIn(ExperimentalCoroutinesApi::class)
class NoteFromPhotoTest {
    private val models = ViewModelStore()
    @Before fun setMain() { Dispatchers.setMain(StandardTestDispatcher()) }
    @After fun cleanUp() { models.clear(); Dispatchers.resetMain() }

    private val home = SpaceId("home")
    private val work = SpaceId("work")
    private val notes = FakeNoteRepository(emptyList())
    private lateinit var messages: Messages

    private class Reader(val answer: PhotoReading) : AiProvider {
        override suspend fun extractTasks(engine: AiEngine, request: TaskExtractionRequest) = AiExtraction.Unavailable
        override suspend fun readPhoto(engine: AiEngine, photo: String) = answer
    }

    private fun TestScope.model(answer: PhotoReading, settings: FakeSettingsRepository = FakeSettingsRepository()): NotesViewModel {
        messages = Messages(backgroundScope)
        val model = NotesViewModel(
            NotesMode.Notes, notes,
            FakeSpaceRepository(listOf(Space("Home", palette = 0, id = home), Space("Work", palette = 1, id = work))),
            FakeProjectRepository(), settings, FakeTrashRepository(), messages, backgroundScope, SavedStateHandle(),
            StandardTestDispatcher(testScheduler), readPhotoText = ReadPhotoText(settings, Reader(answer)),
        )
        models.put("notes", model)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect {} }
        runCurrent()
        return model
    }

    @Test fun theTextIsANewNoteOfAddsSpaceWithAllItsTitleFromTheText() = runTest {
        val settings = FakeSettingsRepository()
        settings.settings.value = settings.settings.value.copy(currentSpace = work)
        val model = model(PhotoReading.Read("# Lista della spesa\n- pane\n- latte"), settings)
        val id = model.noteFromPhoto("content://photo")!!
        val note = notes.notes.value.single { it.id == id }
        assertEquals(work, note.space)
        assertEquals("# Lista della spesa\n- pane\n- latte", note.body)
        assertEquals("Lista della spesa", note.title)
    }

    @Test fun withoutTextNoNoteIsMadeAndTheUserIsToldWhy() = runTest {
        val model = model(PhotoReading.KeyMissing)
        assertNull(model.noteFromPhoto("content://photo"))
        assertEquals(emptyList<Any>(), notes.notes.value)
        assertEquals(photoReadingMessage(PhotoReading.KeyMissing), messages.current.value?.text)
    }
}
