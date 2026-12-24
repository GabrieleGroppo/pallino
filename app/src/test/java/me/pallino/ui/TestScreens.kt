package me.pallino.ui

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.SemanticsActions
import kotlinx.coroutines.Dispatchers
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import me.pallino.AppContainer
import me.pallino.data.TestData
import me.pallino.data.Note
import me.pallino.data.NoteId
import me.pallino.ui.notes.NoteRoute
import me.pallino.ui.notes.NoteViewModel
import me.pallino.ui.focus.FocusRoute
import me.pallino.ui.focus.FocusViewModel
import me.pallino.data.TaskId
import me.pallino.ui.tasks.TaskRoute
import me.pallino.ui.tasks.TaskViewModel

/** The lock of a note's page, as TalkBack calls it: "On", only read, or "Off", written in. */
const val LOCK = "Locked"

private fun ComposeTestRule.locked(on: Boolean) = onAllNodes(hasContentDescription(LOCK) and hasStateDescription(if (on) "On" else "Off")).fetchSemanticsNodes().isNotEmpty()

/** Unlock if needed, then explicitly focus the text at the saved cursor. */
fun ComposeTestRule.startWriting() {
    if (locked(on = true)) onNodeWithContentDescription(LOCK).performClick()
    onNodeWithContentDescription("Note").performSemanticsAction(SemanticsActions.RequestFocus)
}

fun ComposeTestRule.lockNote() {
    if (locked(on = false)) onNodeWithContentDescription(LOCK).performClick()
}

/** A note's page is shown, locked or open. */
fun ComposeTestRule.notePageShown() = onAllNodesWithContentDescription(LOCK).fetchSemanticsNodes().isNotEmpty()

/* The screens as the app shows them, with their ViewModels on a store's repositories, for screen tests. */

/** Shows the messages the ViewModels post with [toaster], as the app's root does. */
@Composable
fun ShowMessages(container: AppContainer, toaster: Toaster) {
    val message by container.messages.current.collectAsState()
    LaunchedEffect(message) {
        message?.let { m ->
            if (m.action == null) toaster.show(m.text) else toaster.show(m.text, m.action) { container.messages.act(m.id) }
            container.messages.shown(m.id)
        }
    }
}

@Composable
fun NoteDetailScreen(
    data: TestData, noteId: NoteId, toaster: Toaster, onBack: () -> Unit, initialEditing: Boolean = false,
) {
    val container = data.container
    ShowMessages(container, toaster)
    NoteRoute(
        NoteViewModel.factory(container, noteId, Dispatchers.Unconfined), noteId, toaster, onBack, initialEditing = initialEditing,
    )
}

@Composable
fun TaskScreen(
    data: TestData, taskId: TaskId, toaster: Toaster, onBack: () -> Unit, onOpenTask: (TaskId) -> Unit = {},
) {
    val container = data.container
    ShowMessages(container, toaster)
    TaskRoute(TaskViewModel.factory(container, taskId), taskId, onBack, onOpenTask)
}

@Composable
fun FocusScreen(
    data: TestData, toaster: Toaster, onOpenTask: (TaskId) -> Unit = {}, onExit: () -> Unit = {},
) {
    val container = data.container
    ShowMessages(container, toaster)
    val model = remember(container) {
        FocusViewModel(
            container.tasks, container.spaces, container.projects, container.today, container.trash, container.messages,
        )
    }
    FocusRoute(model, onOpenTask, onExit = onExit)
}

/** What a tap does, as TalkBack says it: "Go to folder", "Show the month". */
fun hasClickLabel(label: String) = SemanticsMatcher("tap: $label") { it.config.getOrNull(SemanticsActions.OnClick)?.label == label }
