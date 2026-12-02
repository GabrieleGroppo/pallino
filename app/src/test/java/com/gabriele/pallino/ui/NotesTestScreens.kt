package com.gabriele.pallino.ui

import kotlinx.coroutines.Dispatchers
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.SavedStateHandle
import com.gabriele.pallino.AppContainer
import com.gabriele.pallino.data.TestData
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.ui.menu.MenuActions
import com.gabriele.pallino.ui.notes.NoteRoute
import com.gabriele.pallino.ui.notes.NoteViewModel
import com.gabriele.pallino.ui.notes.NotesMode
import com.gabriele.pallino.ui.notes.NotesRoute
import com.gabriele.pallino.ui.notes.NotesViewModel
import com.gabriele.pallino.ui.capture.CaptureRoute
import com.gabriele.pallino.ui.capture.CaptureState
import com.gabriele.pallino.ui.capture.CaptureViewModel
import com.gabriele.pallino.ui.focus.FocusRoute
import com.gabriele.pallino.ui.focus.FocusViewModel
import com.gabriele.pallino.ui.focus.PomodoroViewModel
import com.gabriele.pallino.data.TaskId
import com.gabriele.pallino.ui.tasks.TaskCommands
import com.gabriele.pallino.ui.tasks.TaskRoute
import com.gabriele.pallino.ui.tasks.TaskViewModel
import com.gabriele.pallino.ui.tasks.TasksRoute
import com.gabriele.pallino.ui.tasks.TasksViewModel

/** The lock of a note's page, as TalkBack calls it: locked (read only), and open (written in). */
const val LOCK = "Lock: read only"
const val UNLOCK = "Unlock to write"

/** Writing a note from where the cursor was left: locked first if it is open, then unlocked. */
fun ComposeTestRule.startWriting() {
    if (onAllNodesWithContentDescription(LOCK).fetchSemanticsNodes().isNotEmpty()) onNodeWithContentDescription(LOCK).performClick()
    onNodeWithContentDescription(UNLOCK).performClick()
}

/** The note locked: only read, its preview. */
fun ComposeTestRule.lockNote() {
    onNodeWithContentDescription(LOCK).performClick()
}

/** A note's page is shown, locked or open. */
fun ComposeTestRule.notePageShown() =
    onAllNodes(hasContentDescription(LOCK) or hasContentDescription(UNLOCK)).fetchSemanticsNodes().isNotEmpty()

/* The notes screens as the app shows them, with their ViewModels on a store's repositories, for screen tests. */

/** The menu, Search and the + of a screen on its own: they go nowhere. */
private val NoMenu = MenuActions({}, {}, {})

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
fun NotesScreen(
    data: TestData, onNav: (NavTab) -> Unit, onOpenNote: (NoteId) -> Unit, archive: Boolean = false, templates: Boolean = false,
    onOpenArchive: () -> Unit = {}, onBack: () -> Unit = {}, onOpenTemplates: () -> Unit = {}, onCreateTemplate: (SpaceId) -> Unit = {},
) {
    val container = data.container
    val mode = if (templates) NotesMode.Templates else if (archive) NotesMode.Archive else NotesMode.Notes
    val model = remember(container, mode) {
        NotesViewModel(
            mode, container.notes, container.spaces, container.projects, container.settings, container.trash,
            container.messages, container.appScope, SavedStateHandle(), Dispatchers.Unconfined,
        )
    }
    NotesRoute(
        model, onNav, onOpenNote, onOpenArchive, onBack, onOpenTemplates, onCreateTemplate,
        menu = if (mode == NotesMode.Notes) NoMenu else null,
    )
}

@Composable
fun NoteDetailScreen(
    data: TestData, noteId: NoteId, toaster: Toaster, onBack: () -> Unit, initialEditing: Boolean = false,
    onUseTemplate: (NoteId) -> Unit = {}, onOpenNote: (NoteId) -> Unit = {},
) {
    val container = data.container
    ShowMessages(container, toaster)
    NoteRoute(
        NoteViewModel.factory(container, noteId, Dispatchers.Unconfined), noteId, toaster, onBack, onOpenNote = onOpenNote,
        initialEditing = initialEditing, onUseTemplate = onUseTemplate,
    )
}

@Composable
fun TasksScreen(
    data: TestData, toaster: Toaster, onNav: (NavTab) -> Unit, onOpenTask: (TaskId) -> Unit = {}, noteFilter: NoteId? = null,
    onClearNoteFilter: () -> Unit = {},
) {
    val container = data.container
    ShowMessages(container, toaster)
    val model = remember(container) {
        TasksViewModel(
            container.tasks, container.notes, container.spaces, container.projects, container.settings, container.today,
            TaskCommands(container.tasks, container.messages),
        )
    }
    TasksRoute(model, onNav, onOpenTask, noteFilter, onClearNoteFilter, NoMenu)
}

@Composable
fun TaskScreen(
    data: TestData, taskId: TaskId, toaster: Toaster, onBack: () -> Unit, onOpenNote: (NoteId) -> Unit = {}, onOpenTask: (TaskId) -> Unit = {},
) {
    val container = data.container
    ShowMessages(container, toaster)
    TaskRoute(TaskViewModel.factory(container, taskId), taskId, onBack, onOpenNote, onOpenTask)
}

@Composable
fun CaptureScreen(
    data: TestData, state: CaptureState, toaster: Toaster, onClose: () -> Unit = {}, onSaved: (String) -> Unit = {},
) {
    val container = data.container
    ShowMessages(container, toaster)
    val model = remember(container) {
        CaptureViewModel(container.tasks, container.notes, container.spaces, container.projects, container.places, container.settings, container.messages)
    }
    CaptureRoute(model, state, toaster, onClose, onSaved)
}

@Composable
fun FocusScreen(
    data: TestData, toaster: Toaster, onNav: (NavTab) -> Unit, onOpenTask: (TaskId) -> Unit = {},
    pomodoro: PomodoroViewModel? = null, onOpenPomodoro: () -> Unit = {},
) {
    val container = data.container
    ShowMessages(container, toaster)
    val model = remember(container) {
        FocusViewModel(
            container.tasks, container.spaces, container.projects, container.settings, container.today,
            container.trash, container.messages,
        )
    }
    FocusRoute(model, onNav, onOpenTask, pomodoro = pomodoro, onOpenPomodoro = onOpenPomodoro, menu = NoMenu)
}
