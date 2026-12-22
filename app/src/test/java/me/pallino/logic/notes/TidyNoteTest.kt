package me.pallino.logic.notes

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.pallino.data.FakeSettingsRepository
import me.pallino.data.ai.AiEngine
import me.pallino.data.ai.AiExtraction
import me.pallino.data.ai.AiMode
import me.pallino.data.ai.AiProvider
import me.pallino.data.ai.CloudAi
import me.pallino.data.ai.NoteTidy
import me.pallino.data.ai.TaskExtractionRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tidy Markdown: where a note goes, and what of its answer is taken. */
class TidyNoteTest {
    private class Ai(var answer: NoteTidy) : AiProvider {
        val asked = mutableListOf<Pair<AiEngine, String>>()
        override suspend fun extractTasks(engine: AiEngine, request: TaskExtractionRequest) = AiExtraction.Unavailable
        override suspend fun tidyNote(engine: AiEngine, text: String): NoteTidy = answer.also { asked += engine to text }
    }

    private val settings = FakeSettingsRepository()
    private fun choose(mode: AiMode, cloud: CloudAi = CloudAi.Google) {
        settings.settings.value = settings.settings.value.copy(aiMode = mode, cloudAi = cloud)
    }

    @Test fun aNoteGoesToTheServicePickedAndOnlyThere() = runTest {
        val ai = Ai(NoteTidy.Success("- one\n- two"))
        val tidy = TidyNote(settings, ai)
        for (mode in listOf(AiMode.Off, AiMode.OnDevice)) {
            choose(mode)
            assertFalse(tidy.observeOffered().first())
            assertEquals(NoteTidy.Unavailable, tidy("* one\n* two"))
        }
        assertTrue(ai.asked.isEmpty())
        choose(AiMode.Cloud, CloudAi.Mistral)
        assertTrue(tidy.observeOffered().first())
        assertEquals(NoteTidy.Success("- one\n- two"), tidy("* one\n* two"))
        assertEquals(listOf<Pair<AiEngine, String>>(AiEngine.Cloud(CloudAi.Mistral) to "* one\n* two"), ai.asked)
        assertFalse(TidyNote(settings, null).observeOffered().first())
    }

    @Test fun otherWordsAreRefusedWhateverTheModelSays() = runTest {
        choose(AiMode.Cloud)
        val ai = Ai(NoteTidy.Success("- one\n- three"))
        val tidy = TidyNote(settings, ai)
        assertEquals(NoteTidy.InvalidResponse, tidy("* one\n* two"))
        // the last line break is the note's
        ai.answer = NoteTidy.Success("- one\n\n")
        assertEquals(NoteTidy.Success("- one\n"), tidy("* one\n"))
        ai.answer = NoteTidy.KeyMissing
        assertEquals(NoteTidy.KeyMissing, tidy("* one"))
    }

    @Test fun anEmptyNoteIsTidyAndGoesNowhere() = runTest {
        choose(AiMode.Cloud)
        val ai = Ai(NoteTidy.Failed)
        assertEquals(NoteTidy.Success(" \n"), TidyNote(settings, ai)(" \n"))
        assertTrue(ai.asked.isEmpty())
    }
}
