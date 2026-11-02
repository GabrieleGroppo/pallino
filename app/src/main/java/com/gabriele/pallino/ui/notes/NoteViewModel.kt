package com.gabriele.pallino.ui.notes

import com.gabriele.pallino.data.settings.SettingsRepository
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.gabriele.pallino.AppContainer
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.NoteType
import com.gabriele.pallino.data.Project
import com.gabriele.pallino.data.ProjectId
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.notes.NoteRepository
import com.gabriele.pallino.data.places.PlaceRepository
import com.gabriele.pallino.data.projects.ProjectRepository
import com.gabriele.pallino.data.spaces.SpaceRepository
import com.gabriele.pallino.data.tasks.TaskRepository
import com.gabriele.pallino.data.trash.TrashRepository
import com.gabriele.pallino.logic.Proposed
import com.gabriele.pallino.logic.autoTitle
import com.gabriele.pallino.logic.clearDone
import com.gabriele.pallino.logic.extractTasks
import com.gabriele.pallino.logic.notePallino
import com.gabriele.pallino.logic.similarNotes
import com.gabriele.pallino.ui.common.Messages
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class NoteUiState(
    val isLoading: Boolean = true,
    /** null once loaded: the note isn't there (deleted, merged away). */
    val note: Note? = null,
    val space: Space? = null,
    /** Every space, to tell apart templates with the same name. */
    val spaces: List<Space> = emptyList(),
    /** The projects of the note's space. */
    val projects: List<Project> = emptyList(),
    /** How many tasks are attached to the note. */
    val linkedTasks: Int = 0,
    /** Notes of its space that look like it, with how much. */
    val similar: List<Pair<Note, Double>> = emptyList(),
    /** The templates "@" can insert while writing. */
    val templates: List<Note> = emptyList(),
    /** The tasks "Extract tasks" proposes, while its sheet is open. */
    val candidates: List<Proposed>? = null,
    /** The note as a .pallino file (with its project and the titles of its tasks). */
    val pallino: String = "",
)

sealed interface NoteAction {
    /** The title or the text was changed in the editor; a title left empty is taken from the text. */
    data class Edited(val title: String, val body: String) : NoteAction
    /** Editing ended: #tags and &project in the text settle. */
    data object FinishedEditing : NoteAction
    data object TogglePin : NoteAction
    data class Archive(val archived: Boolean) : NoteAction
    data class ProjectPicked(val project: ProjectId?) : NoteAction
    data class TagRemoved(val tag: String) : NoteAction
    data class TodoToggled(val line: Int) : NoteAction
    /** Takes the ticked items out of a list, with Undo. */
    data object ClearDone : NoteAction
    data object Delete : NoteAction
    data object ExtractTasks : NoteAction
    data object CandidatesDismissed : NoteAction
    data class CreateTasks(val picked: List<Int>) : NoteAction
}

/**
 * One note's page. The text being edited stays in the screen (with its cursor); each change is saved through here.
 * Deleting or archiving leaves the page, so they run in the app's scope and their Undo outlives the page.
 */
class NoteViewModel(
    private val id: NoteId,
    private val notes: NoteRepository,
    private val tasks: TaskRepository,
    spaces: SpaceRepository,
    projects: ProjectRepository,
    places: PlaceRepository,
    private val settings: SettingsRepository,
    private val trash: TrashRepository,
    private val messages: Messages,
    private val appScope: CoroutineScope,
) : ViewModel() {
    private val candidates = MutableStateFlow<List<Proposed>?>(null)
    private val placeNames = MutableStateFlow<List<String>>(emptyList())
    private var latestTasks = emptyList<Task>()

    init {
        viewModelScope.launch { places.observePlaces().collect { list -> placeNames.value = list.map { it.name } } }
    }

    val uiState: StateFlow<NoteUiState> = combine(
        notes.observeNotes(), tasks.observeTasks(), spaces.observeSpaces(), projects.observeProjects(), candidates,
    ) { all, taskItems, spaceList, projectList, proposed ->
        latestTasks = taskItems
        val note = all.firstOrNull { it.id == id }
        if (note == null) NoteUiState(isLoading = false) else NoteUiState(
            isLoading = false, note = note, space = spaceList.firstOrNull { it.id == note.space }, spaces = spaceList,
            projects = projectList.filter { it.space == note.space }, linkedTasks = taskItems.count { it.noteId == id },
            similar = similarNotes(note, all), templates = all.filter { it.id != id }, candidates = proposed,
            pallino = notePallino(note, taskItems, projectList.firstOrNull { it.id == note.projectId }?.name),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NoteUiState())

    private val note get() = uiState.value.note

    fun onAction(action: NoteAction) {
        val n = note ?: return
        when (action) {
            is NoteAction.Edited -> viewModelScope.launch {
                notes.update(n.copy(title = action.title.ifBlank { autoTitle(n.type, action.body) }, body = action.body))
            }
            NoteAction.FinishedEditing -> appScope.launch { notes.commit(id) }
            NoteAction.TogglePin -> viewModelScope.launch { notes.update(n.copy(pinned = !n.pinned)) }
            is NoteAction.Archive -> appScope.launch {
                val what = what(n)
                notes.archive(id, action.archived)
                if (action.archived) messages.show("$what archived", "Undo") { notes.archive(id, false) }
                else messages.show("$what back in Notes")
            }
            is NoteAction.ProjectPicked -> viewModelScope.launch { notes.update(n.copy(projectId = action.project)) }
            is NoteAction.TagRemoved -> viewModelScope.launch { notes.update(n.copy(tags = n.tags.filterNot { it.equals(action.tag, true) })) }
            is NoteAction.TodoToggled -> viewModelScope.launch { notes.toggleTodo(id, action.line) }
            NoteAction.ClearDone -> viewModelScope.launch {
                notes.update(n.copy(body = clearDone(n.body)))
                messages.show("Done items cleared", "Undo") {
                    notes.update(n)
                    messages.show("Put back")
                }
            }
            NoteAction.Delete -> appScope.launch {
                val entry = notes.delete(id)
                val text = if (n.isTemplate) "Template deleted" else "Note deleted"
                if (entry == null) messages.show(text) else messages.show(text, "Undo") { if (trash.restore(entry)) messages.show("Put back") }
            }
            // "domani sera" in the note: the times set in Profile, as on Add
            NoteAction.ExtractTasks -> viewModelScope.launch {
                candidates.value = extractTasks(n, latestTasks, placeNames.value, settings.observeCapturePreferences().first().dayParts)
            }
            NoteAction.CandidatesDismissed -> candidates.value = null
            is NoteAction.CreateTasks -> {
                val proposed = candidates.value ?: return
                candidates.value = null
                viewModelScope.launch {
                    tasks.addProposed(proposed, action.picked, n.projectId)
                    messages.show("${action.picked.size} " + (if (action.picked.size == 1) "task" else "tasks") + " attached to this note")
                }
            }
        }
    }

    /** A template made from this note, to open; null for a template. */
    suspend fun saveAsTemplate(): Note? = note?.takeUnless { it.isTemplate }?.let { notes.saveAsTemplate(id) }

    /**
     * Merges [other] and this note into the one that stays ([keepCurrent]: this one), with Undo (the absorbed note
     * back with its tasks, the kept one as it was). Returns the note that stays.
     */
    suspend fun merge(other: Note, keepCurrent: Boolean): Note? {
        val n = note ?: return null
        val keptBefore = if (keepCurrent) n else other
        val result = (if (keepCurrent) notes.merge(n.id, other.id) else notes.merge(other.id, n.id)) ?: return null
        messages.show("Merged into “${result.kept.title}”", "Undo") {
            val trashed = result.trashed
            if (trashed != null && trash.restore(trashed)) {
                notes.update(keptBefore)
                messages.show("Put back")
            }
        }
        return result.kept
    }

    private fun what(n: Note) = if (n.isTemplate) "Template" else if (n.type == NoteType.List) "List" else "Note"

    companion object {
        fun factory(container: AppContainer, id: NoteId) = viewModelFactory {
            initializer {
                NoteViewModel(
                    id, container.notes, container.tasks, container.spaces, container.projects, container.places, container.settings,
                    container.trash,
                    container.messages, container.appScope,
                )
            }
        }
    }
}
