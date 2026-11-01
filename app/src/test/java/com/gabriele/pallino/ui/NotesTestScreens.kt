package com.gabriele.pallino.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.SavedStateHandle
import com.gabriele.pallino.AppContainer
import com.gabriele.pallino.data.AppStore
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.ui.notes.NoteRoute
import com.gabriele.pallino.ui.notes.NoteViewModel
import com.gabriele.pallino.ui.notes.NotesMode
import com.gabriele.pallino.ui.notes.NotesRoute
import com.gabriele.pallino.ui.notes.NotesViewModel
import com.gabriele.pallino.data.TaskId
import com.gabriele.pallino.ui.tasks.TaskCommands
import com.gabriele.pallino.ui.tasks.TaskRoute
import com.gabriele.pallino.ui.tasks.TaskViewModel
import com.gabriele.pallino.ui.tasks.TasksRoute
import com.gabriele.pallino.ui.tasks.TasksViewModel

/* The notes screens as the app shows them, with their ViewModels on a store's repositories, for screen tests. */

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
    store: AppStore, onNav: (NavTab) -> Unit, onOpenNote: (Note) -> Unit, archive: Boolean = false, templates: Boolean = false,
    onOpenArchive: () -> Unit = {}, onBack: () -> Unit = {}, onOpenTemplates: () -> Unit = {}, onCreateTemplate: (SpaceId) -> Unit = {},
) {
    val container = remember(store) { AppContainer(store) }
    val mode = if (templates) NotesMode.Templates else if (archive) NotesMode.Archive else NotesMode.Notes
    val model = remember(container, mode) {
        NotesViewModel(mode, container.notes, container.spaces, container.projects, container.settings, SavedStateHandle())
    }
    NotesRoute(model, onNav, onOpenNote, onOpenArchive, onBack, onOpenTemplates, onCreateTemplate)
}

@Composable
fun NoteDetailScreen(
    store: AppStore, noteId: NoteId, toaster: Toaster, onBack: () -> Unit, initialEditing: Boolean = false,
    onUseTemplate: (NoteId) -> Unit = {}, onOpenNote: (NoteId) -> Unit = {},
) {
    val container = remember(store) { AppContainer(store) }
    ShowMessages(container, toaster)
    NoteRoute(
        NoteViewModel.factory(container, noteId), noteId, toaster, onBack, onOpenNote = onOpenNote,
        initialEditing = initialEditing, onUseTemplate = onUseTemplate,
    )
}

@Composable
fun TasksScreen(
    store: AppStore, toaster: Toaster, onNav: (NavTab) -> Unit, onOpenTask: (TaskId) -> Unit = {}, noteFilter: NoteId? = null,
    onClearNoteFilter: () -> Unit = {},
) {
    val container = remember(store) { AppContainer(store) }
    ShowMessages(container, toaster)
    val model = remember(container) {
        TasksViewModel(
            container.tasks, container.notes, container.spaces, container.projects, container.settings, container.today,
            TaskCommands(container.tasks, container.messages),
        )
    }
    TasksRoute(model, onNav, onOpenTask, noteFilter, onClearNoteFilter)
}

@Composable
fun TaskScreen(
    store: AppStore, taskId: TaskId, toaster: Toaster, onBack: () -> Unit, onOpenNote: (NoteId) -> Unit = {}, onOpenTask: (TaskId) -> Unit = {},
) {
    val container = remember(store) { AppContainer(store) }
    ShowMessages(container, toaster)
    TaskRoute(TaskViewModel.factory(container, taskId), taskId, onBack, onOpenNote, onOpenTask)
}
