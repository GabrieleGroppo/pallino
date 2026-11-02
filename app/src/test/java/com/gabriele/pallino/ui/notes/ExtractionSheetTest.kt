package com.gabriele.pallino.ui.notes

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.gabriele.pallino.data.*
import com.gabriele.pallino.data.ai.AiExtraction
import com.gabriele.pallino.data.tasks.Proposed
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ExtractionSheetTest {
    @get:Rule val rule = createComposeRule()
    private val space = Space("Personal", id = PERSONAL)
    private val proposal = Proposed(Task(TaskId.new(), PERSONAL, "Call Luca"), evidence = "I will call Luca")

    @Test fun editsRemainProposalsUntilExplicitConfirmation() {
        var edited: Proposed? = null
        rule.setContent { MaterialTheme { Box(Modifier.fillMaxSize()) { ProposalEditor(0, proposal, listOf(proposal), {}, { edited = it }) } } }
        rule.onNode(hasSetTextAction() and hasText("Call Luca")).performTextReplacement("Phone Luca")
        rule.onNodeWithContentDescription("Planned date (YYYY-MM-DD)").performTextInput("2026-11-04")
        rule.onNodeWithText("Save proposal").performClick()
        assertEquals("Phone Luca", edited!!.task.title)
        assertEquals("2026-11-04", edited!!.task.day.toString())
    }

    @Test fun sheetShowsEvidenceAndConfirmsOnlySelectedProposals() {
        val actions = mutableListOf<NoteAction>()
        rule.setContent { MaterialTheme { ExtractSheet(NoteUiState(candidates = listOf(proposal)), space, actions::add) } }
        rule.onNodeWithText("“I will call Luca”").assertExists()
        assertTrue(actions.isEmpty())
        rule.onNodeWithText("Create 1 task").performClick()
        assertEquals(NoteAction.CreateTasks(listOf(0)), actions.single())
    }

    @Test fun invalidDatesCannotBeSavedAndSubtaskCanBecomeTopLevel() {
        val child = proposal.copy(parent = 0)
        var edited: Proposed? = null
        rule.setContent { MaterialTheme { ProposalEditor(1, child, listOf(proposal, child), {}, { edited = it }) } }
        rule.onNodeWithContentDescription("Planned date (YYYY-MM-DD)").performTextInput("2026-02-30")
        rule.onNodeWithText("Save proposal").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Planned date (YYYY-MM-DD)").performTextClearance()
        rule.onNodeWithText("Subtask of Call Luca").performClick()
        rule.onNodeWithText("Top-level task").performClick()
        rule.onNodeWithText("Save proposal").performClick()
        assertNull(edited!!.parent)
    }

    @Test fun emptyResultAndInvalidResponseRemainRecoverable() {
        val state = androidx.compose.runtime.mutableStateOf(NoteUiState(candidates = emptyList()))
        val actions = mutableListOf<NoteAction>()
        rule.setContent { MaterialTheme { ExtractSheet(state.value, space, actions::add) } }
        rule.onNodeWithText("No new actions found.").assertExists()
        rule.runOnIdle { state.value = NoteUiState(extractionProblem = AiExtraction.InvalidResponse) }
        rule.onNodeWithText("Try again").performClick()
        assertEquals(NoteAction.ExtractTasks, actions.single())
    }

    @Test fun missingModelOffersExplicitRecovery() {
        val actions = mutableListOf<NoteAction>()
        rule.setContent { MaterialTheme { ExtractSheet(NoteUiState(extractionProblem = AiExtraction.ModelMissing), space, actions::add) } }
        rule.onNodeWithText("Download it in Profile → AI", substring = true).assertExists()
        rule.onNodeWithText("AI settings").assertDoesNotExist()
        rule.onNodeWithText("Use rules").performClick()
        assertEquals(NoteAction.ExtractWithRules, actions.single())
        rule.onNodeWithText("Try again").performClick()
        assertEquals(NoteAction.ExtractTasks, actions.last())
    }

    @Test fun cloudProblemsSayWhatToDoAndKeepTheWayOut() {
        val state = androidx.compose.runtime.mutableStateOf(NoteUiState(extractionProblem = AiExtraction.KeyMissing))
        val actions = mutableListOf<NoteAction>()
        rule.setContent { MaterialTheme { ExtractSheet(state.value, space, actions::add) } }
        rule.onNodeWithText("add your Google AI Studio key", substring = true).assertExists()
        rule.runOnIdle { state.value = NoteUiState(extractionProblem = AiExtraction.KeyRejected) }
        rule.onNodeWithText("didn't accept your key", substring = true).assertExists()
        rule.runOnIdle { state.value = NoteUiState(extractionProblem = AiExtraction.RateLimited) }
        rule.onNodeWithText("over its quota", substring = true).assertExists()
        rule.runOnIdle { state.value = NoteUiState(extractionProblem = AiExtraction.Offline) }
        rule.onNodeWithText("Couldn't reach Google AI Studio", substring = true).assertExists()
        rule.onNodeWithText("Use rules").performClick()
        assertEquals(NoteAction.ExtractWithRules, actions.single())
    }

    @Test fun staleReviewCannotBeConfirmed() {
        rule.setContent { MaterialTheme { ExtractSheet(NoteUiState(candidates = listOf(proposal), extractionStale = true), space, {}) } }
        rule.onNodeWithText("Create 1 task").assertIsNotEnabled()
        rule.onNodeWithText("Extract again").assertExists()
    }

    @Test fun waitingMascotRemainsCancellable() {
        val actions = mutableListOf<NoteAction>()
        rule.setContent { MaterialTheme { ExtractSheet(NoteUiState(extracting = true), space, actions::add) } }
        rule.onNodeWithContentDescription("Pallino thinking").assertExists()
        rule.onNodeWithText("Extracting on this device…").assertExists()
        rule.onNodeWithText("Cancel").performClick()
        assertEquals(NoteAction.CandidatesDismissed, actions.single())
    }

    @Test fun waitingSaysWhenTheNoteIsReadInTheCloud() {
        rule.setContent { MaterialTheme { ExtractSheet(NoteUiState(extracting = true, extractingInCloud = true), space, {}) } }
        rule.onNodeWithContentDescription("Pallino thinking").assertExists()
        rule.onNodeWithText("Extracting in the cloud…").assertExists()
        rule.onNodeWithText("Extracting on this device…").assertDoesNotExist()
    }

    @Test fun aProposalShowsEveryFieldItWouldSaveAndNothingElse() {
        val task = proposal.task.copy(
            day = LocalDate.of(2026, 11, 3), time = "3:00 PM", deadline = LocalDate.of(2026, 11, 6), prio = 1, who = "Marco",
            location = "via Roma", tags = listOf("bici", "casa"), recurrence = com.gabriele.pallino.data.Recurrence(com.gabriele.pallino.data.RepeatUnit.Week),
            reminders = listOf(com.gabriele.pallino.data.Reminder.Before(30)),
        )
        assertEquals(
            listOf("Planned: 2026-11-03 3:00 PM", "Due: 2026-11-06", "Priority: Urgent", "@Marco", "At via Roma", "#bici #casa", "Every week", "1 reminder"),
            proposalDetails(task),
        )
        assertEquals(emptyList<String>(), proposalDetails(proposal.task.copy(day = null, deadline = null)))
    }
}
