package com.gabriele.pallino.ui.spaces

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.gabriele.pallino.data.*
import com.gabriele.pallino.data.spaces.SpaceNameConflict
import com.gabriele.pallino.ui.common.Messages
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The page against a space that also changes elsewhere: what was typed is saved, and only that. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class SpaceScreenTest {
    @get:Rule val rule = createComposeRule()
    private val id = SpaceId("uni")
    private val spaces = FakeSpaceRepository(listOf(Space("Editor base", 0, "Old prompt", id = id), Space("Personal", 1, id = SpaceId("p"))))
    private var showing by mutableStateOf(true)

    private fun open() {
        val scope = CoroutineScope(Dispatchers.Main.immediate)
        val model = SpaceViewModel(id, FakeTaskRepository(), FakeNoteRepository(), spaces, FakeProjectRepository(), FakeTrashRepository(), Messages(scope), scope)
        rule.setContent {
            val state by model.uiState.collectAsState()
            if (showing && !state.isLoading) SpaceScreen(state, model, onBack = {})
        }
        rule.waitForIdle()
    }

    private fun name() = rule.onNodeWithContentDescription("Space name")
    private fun stored() = spaces.spaces.value.single { it.id == id }
    private fun changedElsewhere(change: (Space) -> Space) {
        rule.runOnIdle { spaces.spaces.value = spaces.spaces.value.map { if (it.id == id) change(it) else it } }
        rule.waitForIdle()
    }
    private fun leave() {
        showing = false
        rule.waitForIdle()
    }

    @Test fun aNameChangedElsewhereShowsAndLeavingDoesNotSendTheOldOneBack() {
        open()
        changedElsewhere { it.copy(name = "Remote newer") }
        name().assertTextEquals("Remote newer")
        leave()
        assertEquals("Remote newer", stored().name)
    }

    @Test fun openingAndLeavingChangesNothing() {
        open()
        leave()
        assertEquals("Editor base", stored().name)
    }

    @Test fun aTypedNameIsSavedOnLeaving() {
        open()
        name().performTextReplacement("Typed")
        leave()
        assertEquals("Typed", stored().name)
    }

    @Test fun aChangeElsewhereDoesNotReplaceWhatIsBeingTyped() {
        open()
        name().performTextReplacement("Typed")
        changedElsewhere { it.copy(name = "Remote newer") }
        name().assertTextEquals("Typed")
        leave()
        // typed after it: the latest change
        assertEquals("Typed", stored().name)
    }

    @Test fun aPromptChangedElsewhereShowsAndLeavingKeepsIt() {
        open()
        rule.onNode(hasSetTextAction() and hasText("Old prompt")).assertExists()
        changedElsewhere { it.copy(prompt = "Remote prompt") }
        rule.onNode(hasSetTextAction() and hasText("Remote prompt")).assertExists()
        leave()
        assertEquals("Remote prompt", stored().prompt)
    }

    @Test fun aPromptBeingTypedIsNotReplaced() {
        open()
        val field = rule.onNode(hasSetTextAction() and hasText("Old prompt"))
        field.performClick()
        field.performTextReplacement("Typing")
        changedElsewhere { it.copy(prompt = "Remote prompt") }
        rule.onNode(hasSetTextAction() and hasText("Typing")).assertExists()
    }

    @Test fun theDialogOffersBothChoices() {
        val conflict = SpaceNameConflict(SpaceId("a"), "Uni", SpaceId("b"), "Uni 2")
        val chosen = mutableListOf<SpaceConflictAction>()
        rule.setContent { SpaceConflictDialog(conflict) { chosen += it } }
        rule.onNodeWithText("Two spaces called “Uni”").assertExists()
        rule.onNodeWithText("Keep both").performClick()
        rule.onNodeWithText("Merge").performClick()
        assertEquals(listOf(SpaceConflictAction.KeepBoth(conflict), SpaceConflictAction.Merge(conflict)), chosen)
    }
}
