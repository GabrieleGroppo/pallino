package me.pallino.ui.notes

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import me.pallino.data.*
import me.pallino.data.ai.AiExtraction
import me.pallino.data.tasks.Proposed
import me.pallino.logic.prioLabel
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

    @Test fun theEditorChangesEveryFieldOfAProposalAndSavesNothingByItself() {
        val actions = mutableListOf<NoteAction>()
        rule.setContent { MaterialTheme { ExtractSheet(NoteUiState(candidates = listOf(proposal)), space, actions::add) } }
        rule.onNodeWithText("Edit proposal 1").performClick()
        rule.onNode(hasSetTextAction() and hasText("Call Luca")).performTextReplacement("Phone Luca")
        rule.onNodeWithText(prioLabel(1)).performScrollTo().performClick()
        rule.onNode(hasSetTextAction() and hasText("Location")).performScrollTo().performTextReplacement("Office")
        assertTrue(actions.isEmpty())
        rule.onNodeWithText("Save").performClick()
        val edited = (actions.single() as NoteAction.ProposalEdited)
        assertEquals(0, edited.index)
        assertEquals("Phone Luca", edited.proposal.task.title)
        assertEquals(1, edited.proposal.task.prio)
        assertEquals("Office", edited.proposal.task.location)
        // the space, the note and the id stay: the ViewModel takes the edit
        assertEquals(proposal.task.copy(title = "Phone Luca", prio = 1, location = "Office"), edited.proposal.task)
        assertEquals(proposal.evidence, edited.proposal.evidence)
    }

    @Test fun cancellingTheEditorLeavesTheProposal() {
        val actions = mutableListOf<NoteAction>()
        rule.setContent { MaterialTheme { ExtractSheet(NoteUiState(candidates = listOf(proposal)), space, actions::add) } }
        rule.onNodeWithText("Edit proposal 1").performClick()
        rule.onNode(hasSetTextAction() and hasText("Call Luca")).performTextReplacement("Phone Luca")
        rule.onNodeWithContentDescription("Cancel").performClick()
        rule.onNodeWithText("Phone Luca").assertDoesNotExist()
        assertTrue(actions.isEmpty())
    }

    @Test fun sheetShowsEvidenceAndConfirmsOnlySelectedProposals() {
        val actions = mutableListOf<NoteAction>()
        rule.setContent { MaterialTheme { ExtractSheet(NoteUiState(candidates = listOf(proposal)), space, actions::add) } }
        rule.onNodeWithText("“I will call Luca”").assertExists()
        assertTrue(actions.isEmpty())
        rule.onNodeWithText("Create 1 task").performClick()
        assertEquals(NoteAction.CreateTasks(listOf(0)), actions.single())
    }

    @Test fun aProposalBecomesASubtaskOrATaskFromItsCard() {
        val second = Proposed(Task(TaskId.new(), PERSONAL, "Ask about the report"), evidence = "Ask about the report")
        val state = androidx.compose.runtime.mutableStateOf(NoteUiState(candidates = listOf(proposal, second)))
        val actions = mutableListOf<NoteAction>()
        rule.setContent { MaterialTheme { ExtractSheet(state.value, space, actions::add) } }
        // the first has nothing before it to go under
        rule.onAllNodesWithText("Make it a subtask").assertCountEquals(1)
        rule.onNodeWithText("Make it a subtask").performClick()
        rule.onAllNodesWithText("Call Luca").assertCountEquals(2).onLast().performClick()
        assertEquals(NoteAction.ProposalEdited(1, second.copy(parent = 0)), actions.last())
        rule.runOnIdle { state.value = NoteUiState(candidates = listOf(proposal, second.copy(parent = 0))) }
        rule.onNodeWithText("Subtask of Call Luca").performClick()
        rule.onNodeWithText("Top-level task").performClick()
        assertEquals(NoteAction.ProposalEdited(1, second), actions.last())
    }

    @Test fun aProposalUnderATaskTheNoteAlreadyHasSaysWhichAndCanLeaveIt() {
        val gift = Task(TaskId.new(), PERSONAL, "Buy the present")
        val card = Proposed(Task(TaskId.new(), PERSONAL, "Write the card"), evidence = "write the card", under = gift)
        val actions = mutableListOf<NoteAction>()
        rule.setContent { MaterialTheme { ExtractSheet(NoteUiState(candidates = listOf(card)), space, actions::add) } }
        rule.onNodeWithText("Subtask of Buy the present").performClick()
        rule.onNodeWithText("Top-level task").performClick()
        assertEquals(NoteAction.ProposalEdited(0, card.copy(under = null)), actions.single())
    }

    @Test fun aChangeToATaskOfTheNoteSaysWhatChangesAndIsSavedAsAnUpdate() {
        val call = Task(TaskId.new(), PERSONAL, "Call Luca", time = "8:00 AM")
        val change = Proposed(call.copy(time = "9:00 AM"), evidence = "Call Luca at 9am", replaces = call)
        val actions = mutableListOf<NoteAction>()
        rule.setContent { MaterialTheme { ExtractSheet(NoteUiState(candidates = listOf(proposal, change)), space, actions::add) } }
        rule.onNodeWithText("Update · Planned: 8:00 AM → 9:00 AM").assertExists()
        // a task that exists isn't put under another one from here, nor offered to go under
        rule.onNodeWithText("Make it a subtask").assertDoesNotExist()
        rule.onNodeWithText("Create 1, update 1").performClick()
        assertEquals(NoteAction.CreateTasks(listOf(0, 1)), actions.single())
        assertEquals("Update 2 tasks", saveLabel(0, 2))
        assertEquals("Create 1 task", saveLabel(1, 0))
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
        rule.onNodeWithText("add your key in Profile", substring = true).assertExists()
        rule.runOnIdle { state.value = NoteUiState(extractionProblem = AiExtraction.KeyRejected) }
        rule.onNodeWithText("didn't accept your key", substring = true).assertExists()
        rule.runOnIdle { state.value = NoteUiState(extractionProblem = AiExtraction.NoCredit) }
        rule.onNodeWithText("has no plan or credit", substring = true).assertExists()
        rule.runOnIdle { state.value = NoteUiState(extractionProblem = AiExtraction.RateLimited) }
        rule.onNodeWithText("over its quota", substring = true).assertExists()
        rule.runOnIdle { state.value = NoteUiState(extractionProblem = AiExtraction.Offline) }
        rule.onNodeWithText("Couldn't reach the AI service", substring = true).assertExists()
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
            location = "via Roma", tags = listOf("bici", "casa"), recurrence = me.pallino.data.Recurrence(me.pallino.data.RepeatUnit.Week),
            reminders = listOf(me.pallino.data.Reminder.Before(30)),
        )
        assertEquals(
            listOf("Planned: 2026-11-03 3:00 PM", "Due: 2026-11-06", "Priority: Urgent", "@Marco", "At via Roma", "#bici #casa", "Every week", "1 reminder"),
            proposalDetails(task),
        )
        assertEquals(emptyList<String>(), proposalDetails(proposal.task.copy(day = null, deadline = null)))
    }
}
