package me.pallino.ui.notes

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import me.pallino.data.TestData
import me.pallino.data.ai.AiEngine
import me.pallino.data.ai.AiExtraction
import me.pallino.data.ai.AiMode
import me.pallino.data.ai.AiProvider
import me.pallino.data.ai.NoteTidy
import me.pallino.data.ai.TaskExtractionRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Tidy Markdown from a note's menu, as the web's tests/tidy-note.spec.ts: the services are never called. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class TidyNoteScreenTest {
    @get:Rule val rule = createComposeRule()

    private val messy = "Steps\n  - **(a)** \$P < Q\$\n     goes on\n    - **(b)** \$P > Q\$"
    private val tidy = "Steps\n\n- **(a)** \$P < Q\$ goes on\n- **(b)** \$P > Q\$"

    /** The service: its answers wait to be given. */
    private class Ai : AiProvider {
        val asked = mutableListOf<String>()
        var answer = CompletableDeferred<NoteTidy>()
        override suspend fun extractTasks(engine: AiEngine, request: TaskExtractionRequest) = AiExtraction.Unavailable
        override suspend fun tidyNote(engine: AiEngine, text: String): NoteTidy { asked += text; return answer.await() }
        fun gives(tidy: NoteTidy) { answer = CompletableDeferred(tidy) }
    }

    private val ai = Ai()
    private val data = TestData(ai = ai)

    private fun page(mode: AiMode = AiMode.Cloud): NotePage {
        runBlocking { data.container.settings.updateSettings { it.copy(aiMode = mode) } }
        return NotePage(rule, messy, data)
    }

    private fun menu() { rule.onNodeWithContentDescription("More: export, delete").performClick(); rule.waitForIdle() }
    private fun tidyIt() { menu(); rule.onNodeWithText("Tidy Markdown").performClick(); rule.waitForIdle() }
    private fun shown(text: String) = rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    /** What the toast says; none is drawn in these tests, so it is read from where it is kept. */
    private fun told(page: NotePage) = page.toaster.message

    @Test fun itIsInTheMenuOnlyWithAiInTheCloudAndTheNoteOpen() {
        val page = page(AiMode.OnDevice)
        menu()
        assertTrue(shown("Rename"))
        assertTrue(!shown("Tidy Markdown"))
        runBlocking { data.container.settings.updateSettings { it.copy(aiMode = AiMode.Cloud) } }
        rule.waitForIdle()
        assertTrue(shown("Tidy Markdown"))
        rule.onNodeWithText("Preview").performClick()
        menu()
        assertTrue(!shown("Tidy Markdown"))
        assertEquals(messy, page.data.store.note(page.note.id)!!.body)
    }

    @Test fun aNoteIsLaidOutInOneStepAndOtherWordsAreRefused() {
        val page = page()
        ai.gives(NoteTidy.KeyMissing)
        tidyIt()
        assertEquals("Tidy runs in the cloud: add your key in Profile → AI.", told(page))
        assertEquals(messy, page.text)

        ai.gives(NoteTidy.Success(tidy))
        tidyIt()
        assertEquals("Markdown tidied", told(page))
        assertEquals(tidy, page.text)
        assertEquals(listOf(messy, messy), ai.asked)
        rule.runOnIdle { page.toaster.action!!.second() }
        rule.waitForIdle()
        assertEquals(messy, page.text)

        ai.gives(NoteTidy.Success(tidy.replace("P > Q", "P < Q")))
        tidyIt()
        assertEquals("The AI changed more than the layout, or didn’t finish. The note stays as it was.", told(page))
        assertEquals(messy, page.text)
        page.saved(messy)
    }

    @Test fun whatIsWrittenMeanwhileStays() {
        val page = page()
        tidyIt()
        assertEquals("Tidying the Markdown…", told(page))
        // asked once
        menu()
        rule.onNodeWithText("Tidying…").assertIsNotEnabled()
        rule.onNodeWithText("Live").performClick()
        rule.waitForIdle()
        page.cursor(messy.length).type("!")
        ai.answer.complete(NoteTidy.Success(tidy))
        rule.waitForIdle()
        assertEquals("The note changed meanwhile: tidy it again", told(page))
        assertEquals("$messy!", page.text)
    }

    @Test fun cancelledItChangesNothing() {
        val page = page()
        tidyIt()
        rule.runOnIdle { page.toaster.action!!.second() }
        ai.answer.complete(NoteTidy.Success(tidy))
        rule.waitForIdle()
        assertEquals(messy, page.text)
        // it can be asked again
        ai.gives(NoteTidy.Success(tidy))
        tidyIt()
        assertEquals(tidy, page.text)
    }
}
