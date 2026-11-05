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
import com.gabriele.pallino.data.notes.NoteRepository
import com.gabriele.pallino.data.places.PlaceRepository
import com.gabriele.pallino.data.projects.ProjectRepository
import com.gabriele.pallino.data.spaces.SpaceRepository
import com.gabriele.pallino.data.tasks.TaskRepository
import com.gabriele.pallino.data.trash.TrashRepository
import com.gabriele.pallino.data.tasks.Proposed
import com.gabriele.pallino.data.ai.AiEngine
import com.gabriele.pallino.data.ai.AiExtraction
import com.gabriele.pallino.logic.notes.ExtractNoteTasks
import com.gabriele.pallino.logic.notes.NoteExtraction
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import com.gabriele.pallino.logic.autoTitle
import com.gabriele.pallino.logic.bookmarks.BookmarkMarkdown
import com.gabriele.pallino.logic.clearDone
import com.gabriele.pallino.logic.notePallino
import com.gabriele.pallino.logic.similarNotes
import com.gabriele.pallino.logic.withTagsWritten
import com.gabriele.pallino.logic.writtenTags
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
    val extracting: Boolean = false,
    /** The note being extracted has gone to the cloud (Google AI Studio), not the phone's model or the rules. */
    val extractingInCloud: Boolean = false,
    val extractionProblem: AiExtraction? = null,
    val extractionStale: Boolean = false,
    /** The known places, for the location of a proposed task. */
    val placeNames: List<String> = emptyList(),
    /** The note as a .pallino file (with its project and the titles of its tasks). */
    val pallino: String = "",
)

sealed interface NoteAction {
    /** The title or the text was changed in the editor; a title left empty is taken from the text. */
    data class Edited(val title: String, val body: String) : NoteAction
    /** Editing ended: the #tags written become the note's tags (they stay in the text), an &project its project. */
    data object FinishedEditing : NoteAction
    data object TogglePin : NoteAction
    data class Archive(val archived: Boolean) : NoteAction
    data class ProjectPicked(val project: ProjectId?) : NoteAction
    data class TodoToggled(val line: Int) : NoteAction
    /** Takes the ticked items out of a list, with Undo. */
    data object ClearDone : NoteAction
    data object Delete : NoteAction
    data object ExtractTasks : NoteAction
    data object ExtractWithRules : NoteAction
    data class ProposalEdited(val index: Int, val proposal: Proposed) : NoteAction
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
    private val extractNoteTasks: ExtractNoteTasks,
) : ViewModel() {
    private data class Review(
        val source: Note? = null, val proposals: List<Proposed>? = null,
        val busy: Boolean = false, val problem: AiExtraction? = null, val inCloud: Boolean = false,
    )
    private val review = MutableStateFlow(Review())
    private var extractionJob: Job? = null
    private val placeNames = MutableStateFlow<List<String>>(emptyList())

    init {
        viewModelScope.launch { places.observePlaces().collect { list -> placeNames.value = list.map { it.name } } }
    }

    val uiState: StateFlow<NoteUiState> = combine(
        notes.observeNotes(), tasks.observeTasks(), spaces.observeSpaces(), projects.observeProjects(), combine(review, placeNames, ::Pair),
    ) { all, taskItems, spaceList, projectList, (proposed, knownPlaces) ->
        val note = all.firstOrNull { it.id == id }
        if (note == null) NoteUiState(isLoading = false) else NoteUiState(
            isLoading = false, note = note, space = spaceList.firstOrNull { it.id == note.space }, spaces = spaceList,
            projects = projectList.filter { it.space == note.space }, linkedTasks = taskItems.count { it.noteId == id },
            similar = similarNotes(note, all, limit = 50), templates = all.filter { it.id != id }, candidates = proposed.proposals,
            extracting = proposed.busy, extractingInCloud = proposed.busy && proposed.inCloud, extractionProblem = proposed.problem,
            extractionStale = proposed.source != null && proposed.source != note, placeNames = knownPlaces,
            pallino = notePallino(note, taskItems, projectList.firstOrNull { it.id == note.projectId }?.name),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NoteUiState())

    private val note get() = uiState.value.note

    fun onAction(action: NoteAction) {
        val n = note ?: return
        when (action) {
            is NoteAction.Edited -> viewModelScope.launch {
                // the tags are the #tags written: one taken out of the text leaves the note
                notes.update(n.copy(
                    title = action.title.ifBlank { autoTitle(n.type, action.body) }, body = action.body,
                    tags = writtenTags(n.tags, action.title, if (n.type == NoteType.Bookmark) BookmarkMarkdown.notes(action.body) else action.body),
                ))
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
            is NoteAction.TodoToggled -> viewModelScope.launch { notes.toggleTodo(id, action.line) }
            NoteAction.ClearDone -> viewModelScope.launch {
                // the tags of the items taken away leave with them; those kept apart by older versions are written first
                val shown = withTagsWritten(n)
                val body = clearDone(shown.body)
                notes.update(shown.copy(body = body, tags = writtenTags(shown.tags, shown.title, body)))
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
            NoteAction.ExtractTasks -> extract(n, false)
            NoteAction.ExtractWithRules -> extract(n, true)
            is NoteAction.ProposalEdited -> {
                val current = review.value
                val proposals = current.proposals ?: return
                val old = proposals.getOrNull(action.index) ?: return
                val edit = action.proposal
                if (edit.task.title.isBlank() || edit.task.id != old.task.id || edit.task.noteId != id || edit.task.space != n.space) return
                if (edit.parent != null && (edit.under != null || edit.parent !in 0 until action.index || proposals[edit.parent].isSubtask)) return
                // the existing task it was found under can be kept or left, not chosen anew; a change stays a change
                if (edit.under != null && edit.under != old.under) return
                if (edit.replaces != old.replaces || edit.replaces != null && edit.isSubtask) return
                // Making a parent into a subtask promotes its former children to top-level tasks.
                review.value = current.copy(proposals = proposals.mapIndexed { i, p ->
                    when { i == action.index -> edit; edit.isSubtask && p.parent == action.index -> p.copy(parent = null); else -> p }
                })
            }
            NoteAction.CandidatesDismissed -> dismissExtraction()
            is NoteAction.CreateTasks -> {
                val current = review.value
                val source = current.source ?: return
                val proposed = current.proposals ?: return
                if (current.busy) return
                viewModelScope.launch {
                    if (notes.observeNotes().first().firstOrNull { it.id == id } != source) {
                        messages.show("Note changed. Extract tasks again before saving.")
                        return@launch
                    }
                    dismissExtraction()
                    val made = tasks.addProposed(proposed, action.picked, source.projectId, source)
                    val changed = proposed.mapNotNull { it.replaces?.id }.toSet()
                    val updated = made.count { it.id in changed }
                    val attached = made.size - updated
                    fun tasks(n: Int) = "$n " + if (n == 1) "task" else "tasks"
                    messages.show(when {
                        made.isEmpty() -> "No tasks saved. The note or its tasks changed, or these tasks are already linked; extract again."
                        updated == 0 -> "${tasks(attached)} attached to this note"
                        attached == 0 -> "${tasks(updated)} updated"
                        else -> "${tasks(attached)} attached to this note, $updated updated"
                    })
                }
            }
        }
    }

    private fun extract(source: Note, rules: Boolean) {
        extractionJob?.cancel()
        review.value = Review(source = source, busy = true)
        extractionJob = viewModelScope.launch {
            if (extractNoteTasks.engineFor(rules) == AiEngine.Cloud) review.value = review.value.copy(inCloud = true)
            val result = extractNoteTasks(source, placeNames.value, rules)
            ensureActive()
            review.value = when (result) {
                is NoteExtraction.Ready -> Review(source, result.proposals)
                is NoteExtraction.Problem -> Review(source, problem = result.reason)
            }
        }
    }

    fun dismissExtraction() {
        extractionJob?.cancel()
        extractionJob = null
        review.value = Review()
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

    private fun what(n: Note) = when (n.type) {
        NoteType.Template -> "Template"
        NoteType.List -> "List"
        NoteType.Bookmark -> "Bookmark"
        NoteType.Note -> "Note"
    }

    companion object {
        fun factory(container: AppContainer, id: NoteId) = viewModelFactory {
            initializer {
                NoteViewModel(
                    id, container.notes, container.tasks, container.spaces, container.projects, container.places, container.settings,
                    container.trash,
                    container.messages, container.appScope, container.extractNoteTasks,
                )
            }
        }
    }
}
