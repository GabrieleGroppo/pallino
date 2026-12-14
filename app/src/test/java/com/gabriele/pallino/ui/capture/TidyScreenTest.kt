package com.gabriele.pallino.ui.capture

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.text.input.TextFieldValue
import androidx.test.core.app.ApplicationProvider
import com.gabriele.pallino.AppContainer
import com.gabriele.pallino.data.FakeAccountRepository
import com.gabriele.pallino.data.FakeNoteCursorRepository
import com.gabriele.pallino.data.FakeNoteModeRepository
import com.gabriele.pallino.data.ai.AiEngine
import com.gabriele.pallino.data.ai.AiExtraction
import com.gabriele.pallino.data.ai.AiTidy
import com.gabriele.pallino.data.ai.AiProvider
import com.gabriele.pallino.data.ai.LocalModel
import com.gabriele.pallino.data.ai.LocalModelRepository
import com.gabriele.pallino.data.ai.ModelState
import com.gabriele.pallino.data.ai.TaskExtractionRequest
import com.gabriele.pallino.data.ai.TaskTidyProtocol
import com.gabriele.pallino.data.ai.TaskTidyRequest
import com.gabriele.pallino.data.local.PallinoDatabase
import com.gabriele.pallino.data.local.RoomStore
import com.gabriele.pallino.ui.ShowMessages
import com.gabriele.pallino.ui.Toaster
import com.gabriele.pallino.ui.theme.PallinoTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TidyScreenTest {
    @get:Rule val rule = createComposeRule()

    private val written = "rivedere il capitolo 2 della tesi entro venerdì"

    /** Puts the thesis in University, its project Tesi, as the model would; through the protocol, as it checks. */
    private class Ai : AiProvider {
        override suspend fun extractTasks(engine: AiEngine, request: TaskExtractionRequest) = AiExtraction.Unavailable
        override suspend fun tidyTask(engine: AiEngine, request: TaskTidyRequest): AiTidy {
            val reading = request.rules.copy(title = "Rivedi il capitolo 2 della tesi", space = "University", project = "Tesi")
            val raw = "{\"version\":2," + TaskTidyProtocol.json(reading).drop(1)
            return TaskTidyProtocol.parse(raw, request)?.let(AiTidy::Success) ?: AiTidy.InvalidResponse
        }
    }

    private class Models : LocalModelRepository {
        override val states = MutableStateFlow(LocalModel.entries.associateWith { ModelState(100, 100) })
        override suspend fun refresh() = Unit
        override suspend fun download(model: LocalModel) = Unit
        override suspend fun remove(model: LocalModel) = Unit
    }

    private val container = AppContainer(
        RoomStore(PallinoDatabase.inMemory(ApplicationProvider.getApplicationContext()), io = Dispatchers.Unconfined).also { it.prepare() },
        FakeAccountRepository(), localModels = Models(), ai = Ai(), noteCursors = FakeNoteCursorRepository(), noteModes = FakeNoteModeRepository(),
    )
    private lateinit var model: CaptureViewModel
    private lateinit var home: String

    @Before fun open() {
        runBlocking {
            home = container.spaces.getSpaces().first().name
            container.spaces.add("University", 0)
            val uni = container.spaces.getSpaces().first { it.name == "University" }
            container.spaces.update(uni.copy(prompt = "The thesis comes first."))
            container.projects.add(uni.id, "Tesi")
            // AI on the phone: Tidy is there
            container.settings.updateSettings { it.copy(aiMode = com.gabriele.pallino.data.ai.AiMode.OnDevice) }
        }
        model = CaptureViewModel(
            container.tasks, container.notes, container.spaces, container.projects, container.places, container.settings,
            container.messages, tidy = container.tidyTask,
        )
        model.draft.text = TextFieldValue(written)
        val toaster = Toaster()
        rule.setContent {
            PallinoTheme {
                ShowMessages(container, toaster)
                CaptureRoute(model, model.draft, toaster, onClose = {})
            }
        }
    }

    private fun waitDescribed(text: String) =
        rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription(text).fetchSemanticsNodes().isNotEmpty() }

    private fun tidy() {
        waitDescribed("Tidy")
        rule.onNodeWithContentDescription("Tidy").performClick()
        waitDescribed("As written")
    }

    @Test fun theAisReadingIsWrittenOnAddInItsSpaceAndProjectAndSentAsItIs() {
        tidy()
        // the field says it in Add's words, its chips read it, and Add is in University, on Tesi
        assertEquals("Rivedi il capitolo 2 della tesi entro venerdì", model.draft.text.text)
        rule.waitUntil(5_000) { model.uiState.value.space?.name == "University" }
        rule.onAllNodesWithText("Rivedi il capitolo 2 della tesi entro venerdì").fetchSemanticsNodes().let { assertTrue(it.isNotEmpty()) }
        val tesi = runBlocking { container.projects.getProjects().first { it.name == "Tesi" } }
        assertEquals(tesi.id, model.draft.projectId)

        rule.onNodeWithContentDescription("Add task").performTouchInput { click() }
        rule.waitUntil(5_000) { runBlocking { container.tasks.getTasks() }.isNotEmpty() }
        val saved = runBlocking { container.tasks.getTasks() }.single()
        assertEquals("Rivedi il capitolo 2 della tesi", saved.title)
        assertEquals(tesi.space to tesi.id, saved.space to saved.projectId)
        assertNotNull(saved.deadline)
        // what was written is on its page
        assertEquals(written, saved.source)
    }

    @Test fun asWrittenOnTheBarPutsItBackWhereItWasWritten() {
        tidy()
        rule.waitUntil(5_000) { model.uiState.value.space?.name == "University" }
        rule.onNodeWithContentDescription("As written").performClick()
        rule.waitUntil(5_000) { model.uiState.value.space?.name == home }
        assertEquals(written, model.draft.text.text)
        assertNull(model.draft.projectId)
        waitDescribed("Tidy")
    }
}
