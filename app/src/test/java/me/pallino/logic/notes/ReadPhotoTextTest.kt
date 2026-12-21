package me.pallino.logic.notes

import me.pallino.data.FakeSettingsRepository
import me.pallino.data.ai.AiEngine
import me.pallino.data.ai.CloudAi
import me.pallino.data.ai.AiExtraction
import me.pallino.data.ai.AiProvider
import me.pallino.data.ai.AiMode
import me.pallino.data.ai.PhotoReading
import me.pallino.data.ai.TaskExtractionRequest
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The text of a photo goes where Profile → AI says, and comes back as a note holds text. */
class ReadPhotoTextTest {
    private class Reader(val answer: PhotoReading) : AiProvider {
        val asked = mutableListOf<Pair<AiEngine, String>>()
        override suspend fun extractTasks(engine: AiEngine, request: TaskExtractionRequest) = AiExtraction.Unavailable
        override suspend fun readPhoto(engine: AiEngine, photo: String) = answer.also { asked += engine to photo }
    }

    @Test
    fun onThePhoneUnlessAiIsInTheCloud() = runTest {
        val settings = FakeSettingsRepository()
        val reader = Reader(PhotoReading.Read("Ciao"))
        val read = ReadPhotoText(settings, reader)
        assertEquals(PhotoReading.Read("Ciao"), read("content://a"))
        assertTrue(reader.asked.single().first is AiEngine.OnDevice)
        // AI on the phone: the photo stays there too
        settings.settings.value = settings.settings.value.copy(aiMode = AiMode.OnDevice)
        read("content://b")
        assertTrue(reader.asked.last().first is AiEngine.OnDevice)
        settings.settings.value = settings.settings.value.copy(aiMode = AiMode.Cloud)
        read("content://c")
        assertEquals(AiEngine.Cloud(CloudAi.Google) to "content://c", reader.asked.last())
    }

    @Test
    fun theTextIsTidiedAndNothingButSpacesIsNoText() = runTest {
        val settings = FakeSettingsRepository()
        assertEquals(PhotoReading.Read("# Spesa\n- pane\n\nfine"), ReadPhotoText(settings, Reader(PhotoReading.Read("\r\n# Spesa  \r\n- pane\r\n\r\n\r\n\r\nfine \n")))("p"))
        assertEquals(PhotoReading.NoText, ReadPhotoText(settings, Reader(PhotoReading.Read(" \n \n")))("p"))
        assertEquals(PhotoReading.Offline, ReadPhotoText(settings, Reader(PhotoReading.Offline))("p"))
        assertEquals(PhotoReading.Unavailable, ReadPhotoText(settings, null)("p"))
    }
}

/** Where the text of a photo goes in what is being written. */
class InsertPhotoTextTest {
    @Test
    fun onLinesOfItsOwnWithTheCursorAfterIt() {
        assertEquals(TextEdit("Read\n", 5), insertPhotoText("", 0, 0, "Read"))
        assertEquals(TextEdit("Intro\nRead\n", 11), insertPhotoText("Intro", 5, 5, "Read"))
        assertEquals(TextEdit("Intro\nRead\nOutro", 11), insertPhotoText("Intro\nOutro", 6, 6, "Read"))
        assertEquals(TextEdit("A\nRead\nB", 6), insertPhotoText("A\nB", 1, 1, "Read"))
        // in place of what is selected
        assertEquals(TextEdit("A\nRead\n C", 7), insertPhotoText("A old C", 1, 5, "Read"))
    }
}
