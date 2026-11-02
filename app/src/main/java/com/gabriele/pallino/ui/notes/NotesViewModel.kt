package com.gabriele.pallino.ui.notes

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.gabriele.pallino.AppContainer
import com.gabriele.pallino.data.NavigationPreferences
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.Project
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.notes.NoteRepository
import com.gabriele.pallino.data.projects.ProjectRepository
import com.gabriele.pallino.data.settings.NotesPreferences
import com.gabriele.pallino.data.settings.SettingsRepository
import com.gabriele.pallino.data.spaces.SpaceRepository
import com.gabriele.pallino.logic.NO_PROJECT
import com.gabriele.pallino.logic.NoteFilters
import com.gabriele.pallino.logic.filterTags
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the notes list shows: Notes, its archive, or the templates. */
enum class NotesMode { Notes, Archive, Templates }

data class NotesUiState(
    val isLoading: Boolean = true,
    val mode: NotesMode = NotesMode.Notes,
    val spaces: List<Space> = emptyList(),
    /** The space shown, or null for all of them. */
    val space: Space? = null,
    /** One space for every overview, chosen from the rail. */
    val sharedNavigation: Boolean = false,
    /** Labs: the space switcher at the bottom, in a row. */
    val spacePillBottom: Boolean = false,
    /** Where a new template goes: the space shown, else Add's. */
    val newTemplateSpace: SpaceId? = null,
    /** The projects of the space shown. */
    val projects: List<Project> = emptyList(),
    /** The tags of what is shown before filtering, most used first. */
    val tags: List<String> = emptyList(),
    /** The filters as they apply here (a project or a tag no longer here counts as any). */
    val filters: NoteFilters = NoteFilters(),
    /** The project chosen: an id, [NO_PROJECT], or null for any. */
    val projectFilter: String? = null,
    val activeTag: String? = null,
    val pinned: List<Note> = emptyList(),
    val others: List<Note> = emptyList(),
    /** How many notes are in the archive (the Archive button says it). */
    val archivedCount: Int = 0,
    val navigation: NavigationPreferences = NavigationPreferences(),
) {
    val count: Int get() = pinned.size + others.size
}

sealed interface NotesAction {
    data class ScopePicked(val space: SpaceId?) : NotesAction
    data class ProjectPicked(val project: String?) : NotesAction
    data class TagPicked(val tag: String?) : NotesAction
    data class FiltersChanged(val filters: NoteFilters) : NotesAction
}

/**
 * Notes, the archive or the templates. Notes and the archive share the space and filters left last ([NotesPreferences]);
 * the templates have their own space, project and tag, kept for the activity ([SavedStateHandle]).
 */
class NotesViewModel(
    private val mode: NotesMode,
    notes: NoteRepository,
    spaces: SpaceRepository,
    projects: ProjectRepository,
    private val settings: SettingsRepository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val templateScope = saved.getStateFlow<String?>(TEMPLATE_SPACE, null)
    private val templateProject = saved.getStateFlow<String?>(TEMPLATE_PROJECT, null)
    private val templateTag = saved.getStateFlow<String?>(TEMPLATE_TAG, null)
    private val templateChoices = combine(templateScope, templateProject, templateTag, ::Triple)

    val uiState: StateFlow<NotesUiState> = combine(
        notes.observeNotes(), spaces.observeSpaces(), projects.observeProjects(), settings.observeNotesPreferences(), templateChoices,
    ) { all, spaceList, projectList, prefs, (tScope, tProject, tTag) -> state(all, spaceList, projectList, prefs, tScope, tProject, tTag) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NotesUiState(mode = mode))

    private fun state(
        all: List<Note>, spaceList: List<Space>, projectList: List<Project>, prefs: NotesPreferences,
        tScope: String?, tProject: String?, tTag: String?,
    ): NotesUiState {
        val templates = mode == NotesMode.Templates
        val archive = mode == NotesMode.Archive
        val chosen = if (prefs.sharedNavigation) prefs.space else if (templates) tScope?.let(::SpaceId) else prefs.space
        val space = spaceList.firstOrNull { it.id == chosen }
        val scope = space?.id
        val spaceProjects = if (scope != null) projectList.filter { it.space == scope } else emptyList()
        val inScope = all.filter { (if (templates) it.isTemplate else !it.isTemplate && it.archived == archive) && (scope == null || it.space == scope) }
        // options don't disappear merely because another filter narrowed the results
        val tags = inScope.flatMap { it.filterTags().map(String::lowercase) }
            .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
        val filters = prefs.filters.keeping(spaceProjects.map { it.id.value }, tags)
        val projectFilter = if (templates) tProject else filters.project
        val activeTag = if (templates) tTag?.takeIf { it in tags } else filters.tag
        val visible = inScope.filter { n ->
            if (templates) (projectFilter == null || (n.projectId?.value ?: NO_PROJECT) == projectFilter) &&
                (activeTag == null || n.filterTags().any { it.equals(activeTag, true) }) else filters.matches(n)
        }
        // in the archive a pin doesn't count: it is kept for when the note comes back
        val pinned = if (archive || templates) emptyList() else visible.filter { it.pinned }
        return NotesUiState(
            isLoading = false, mode = mode, spaces = spaceList, space = space, sharedNavigation = prefs.sharedNavigation, spacePillBottom = prefs.spacePillBottom,
            newTemplateSpace = scope ?: prefs.currentSpace, projects = spaceProjects, tags = tags, filters = filters,
            projectFilter = projectFilter, activeTag = activeTag, pinned = pinned,
            others = if (archive || templates) visible else visible.filter { !it.pinned },
            archivedCount = all.count { !it.isTemplate && it.archived }, navigation = prefs.navigation,
        )
    }

    fun onAction(action: NotesAction) {
        val state = uiState.value
        when (action) {
            is NotesAction.ScopePicked -> {
                if (mode == NotesMode.Templates || state.sharedNavigation) {
                    saved[TEMPLATE_PROJECT] = null
                    saved[TEMPLATE_TAG] = null
                }
                if (mode == NotesMode.Templates && !state.sharedNavigation) saved[TEMPLATE_SPACE] = action.space?.value
                else viewModelScope.launch { settings.showNotesOf(action.space) }
            }
            is NotesAction.ProjectPicked ->
                if (mode == NotesMode.Templates) saved[TEMPLATE_PROJECT] = action.project
                else viewModelScope.launch { settings.setNoteFilters(state.filters.copy(project = action.project)) }
            is NotesAction.TagPicked ->
                if (mode == NotesMode.Templates) saved[TEMPLATE_TAG] = action.tag
                else viewModelScope.launch { settings.setNoteFilters(state.filters.copy(tag = action.tag)) }
            is NotesAction.FiltersChanged -> viewModelScope.launch { settings.setNoteFilters(action.filters) }
        }
    }

    companion object {
        private const val TEMPLATE_SPACE = "templateSpace"
        private const val TEMPLATE_PROJECT = "templateProject"
        private const val TEMPLATE_TAG = "templateTag"

        fun factory(container: AppContainer, mode: NotesMode) = viewModelFactory {
            initializer {
                NotesViewModel(mode, container.notes, container.spaces, container.projects, container.settings, createSavedStateHandle())
            }
        }
    }
}
