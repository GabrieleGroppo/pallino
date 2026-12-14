package com.gabriele.pallino.ui.notes

import com.gabriele.pallino.logic.NoteKind
import com.gabriele.pallino.logic.notesTab
import com.gabriele.pallino.logic.notes.ReadPhotoText
import com.gabriele.pallino.data.ai.PhotoReading
import com.gabriele.pallino.logic.buildNote
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.gabriele.pallino.AppContainer
import com.gabriele.pallino.data.NavigationPreferences
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.NoteType
import com.gabriele.pallino.data.Project
import com.gabriele.pallino.data.ProjectId
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.notes.NoteHeader
import com.gabriele.pallino.data.notes.NoteRepository
import com.gabriele.pallino.data.projects.ProjectRepository
import com.gabriele.pallino.data.settings.NotesLayout
import com.gabriele.pallino.data.settings.NotesPreferences
import com.gabriele.pallino.data.settings.SavedNoteFilter
import com.gabriele.pallino.data.settings.SettingsRepository
import com.gabriele.pallino.data.spaces.SpaceRepository
import com.gabriele.pallino.data.trash.TrashRepository
import com.gabriele.pallino.logic.NO_PROJECT
import com.gabriele.pallino.logic.NoteFilters
import com.gabriele.pallino.ui.common.Messages
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.gabriele.pallino.logic.transfer.PickedFile
import com.gabriele.pallino.logic.transfer.ImportPickedFile
import com.gabriele.pallino.data.transfer.TransferRepository
import com.gabriele.pallino.data.attachments.AttachmentRepository

/** What the notes list shows: Notes, its archive, or the templates. */
enum class NotesMode { Notes, Archive, Templates }

data class NotesUiState(
    val isLoading: Boolean = true,
    val mode: NotesMode = NotesMode.Notes,
    val spaces: List<Space> = emptyList(),
    /** The space shown, or null for all of them. */
    val space: Space? = null,
    /** Where a new template goes: the space shown, else Add's. */
    val newTemplateSpace: SpaceId? = null,
    /** The projects of the space shown. */
    val projects: List<Project> = emptyList(),
    /** Every project's name, for what a card says of where its note is. */
    val projectNames: Map<ProjectId, String> = emptyMap(),
    /** The key of each project's icon ([com.gabriele.pallino.data.Project.icon]), as [projectNames] its name. */
    val projectIcons: Map<ProjectId, String> = emptyMap(),
    /** The tags of what is shown before filtering (in Notes, of the tab shown), most used first. */
    val tags: List<String> = emptyList(),
    /** The filters as they apply here (a project or a tag no longer here counts as any). */
    val filters: NoteFilters = NoteFilters(),
    /** The project chosen: an id, [NO_PROJECT], or null for any. */
    val projectFilter: String? = null,
    val activeTag: String? = null,
    /** The filters the user kept, of the tab shown in Notes, without those for a tag nothing here has. */
    val savedFilters: List<SavedNoteFilter> = emptyList(),
    /** The names of every filter kept, those not shown here too: a name is there once. */
    val filterNames: List<String> = emptyList(),
    val pinned: List<NoteCardUi> = emptyList(),
    val others: List<NoteCardUi> = emptyList(),
    /** How many notes are in the archive (the Archive button says it). */
    val archivedCount: Int = 0,
    val navigation: NavigationPreferences = NavigationPreferences(),
    /** The notes selected, among those shown: what is out of sight is never acted on. */
    val selected: Set<NoteId> = emptySet(),
    /** Cards in two columns, or one note per row (Notes ⋯, for the archive and the templates too). */
    val layout: NotesLayout = NotesLayout.Default,
    /** Labs: the dots of the spaces at the right edge, on Notes (the archive and the templates have chips). */
    val spaceDots: Boolean = false,
) {
    val count: Int get() = pinned.size + others.size

    /** Every note selected is pinned: Pin unpins them. */
    val selectionPinned: Boolean get() = selected.isNotEmpty() && pinned.map { it.id }.toSet().containsAll(selected)

    /** The kept filter that is the one applied, if any: the project shown isn't part of it. */
    val appliedFilter: SavedNoteFilter? get() = filters.copy(project = null).let { now -> savedFilters.firstOrNull { it.filters == now } }
}

internal fun noteCount(n: Int) = if (n == 1) "1 note" else "$n notes"

sealed interface NotesAction {
    data class ScopePicked(val space: SpaceId?) : NotesAction
    data class ProjectPicked(val project: String?) : NotesAction
    data class TagPicked(val tag: String?) : NotesAction
    data class FiltersChanged(val filters: NoteFilters) : NotesAction
    /** Notes or bookmarks: each tab shows its filters, those of the other are kept for it. */
    data class TabPicked(val tab: NoteKind) : NotesAction
    /** Cards in two columns, or one note per row. */
    data class LayoutChanged(val layout: NotesLayout) : NotesAction
    /** A kept filter: applied, or taken off when it is the one applied. The project shown stays. */
    data class SavedFilterPicked(val id: String) : NotesAction
    /** Keeps the filters applied now as [name], in the place of the one with that name. */
    data class FilterSaved(val name: String) : NotesAction
    data class SavedFilterRenamed(val id: String, val name: String) : NotesAction
    data class SavedFilterDeleted(val id: String) : NotesAction
    data class SelectionToggled(val id: NoteId) : NotesAction
    data object SelectionCleared : NotesAction
    /** The selected notes go to the archive, or come back from it. */
    data object ArchiveSelected : NotesAction
    /** The selected notes are pinned at the top, or unpinned when they all are. */
    data object PinSelected : NotesAction
    data object DeleteSelected : NotesAction
}

/**
 * Notes, the archive or the templates. Notes and the archive share the space and filters left last ([NotesPreferences]);
 * the templates have their own space, project and tag, kept for the activity ([SavedStateHandle]). It reads the notes
 * without their text ([NoteHeader]); what is shown is worked out on [compute], a card only when its note changes.
 */
class NotesViewModel(
    private val mode: NotesMode,
    private val notes: NoteRepository,
    spaces: SpaceRepository,
    projects: ProjectRepository,
    private val settings: SettingsRepository,
    private val trash: TrashRepository,
    private val messages: Messages,
    private val appScope: CoroutineScope,
    private val saved: SavedStateHandle,
    compute: CoroutineDispatcher,
    /** Where Import puts the notes of a picked file, with their pictures; none in tests that don't need it. */
    transfer: TransferRepository? = null,
    attachments: AttachmentRepository? = null,
    /** Reads the text of a photo, for a new note; none in tests that don't need it. */
    private val readPhotoText: ReadPhotoText? = null,
) : ViewModel() {
    private val importPicked = transfer?.let { ImportPickedFile(it, attachments) }
    /** The cards made, with the note each was made from: one is made again only when its note changes. */
    private val cards = HashMap<NoteId, Pair<NoteHeader, NoteCardUi>>()

    private fun card(n: NoteHeader): NoteCardUi =
        cards[n.id]?.takeIf { it.first == n }?.second ?: noteCardUi(n).also { cards[n.id] = n to it }

    private val templateScope = saved.getStateFlow<String?>(TEMPLATE_SPACE, null)
    private val templateProject = saved.getStateFlow<String?>(TEMPLATE_PROJECT, null)
    private val templateTag = saved.getStateFlow<String?>(TEMPLATE_TAG, null)
    private val templateChoices = combine(templateScope, templateProject, templateTag, ::Triple)
    private val selection = saved.getStateFlow(SELECTED, ArrayList<String>())

    val uiState: StateFlow<NotesUiState> = combine(
        combine(
            notes.observeNoteHeaders(), spaces.observeSpaces(), projects.observeProjects(), settings.observeNotesPreferences(), templateChoices,
        ) { all, spaceList, projectList, prefs, (tScope, tProject, tTag) -> state(all, spaceList, projectList, prefs, tScope, tProject, tTag) },
        selection,
    ) { state, ids -> state.copy(selected = (state.pinned + state.others).map { it.id }.filter { it.value in ids }.toSet()) }
        .flowOn(compute)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NotesUiState(mode = mode))

    private fun state(
        all: List<NoteHeader>, spaceList: List<Space>, projectList: List<Project>, prefs: NotesPreferences,
        tScope: String?, tProject: String?, tTag: String?,
    ): NotesUiState {
        val templates = mode == NotesMode.Templates
        val archive = mode == NotesMode.Archive
        val chosen = if (templates) tScope?.let(::SpaceId) else prefs.space
        val space = spaceList.firstOrNull { it.id == chosen }
        val scope = space?.id
        val spaceProjects = if (scope != null) projectList.filter { it.space == scope } else emptyList()
        // the cards of the notes gone go too
        val ids = all.mapTo(HashSet()) { it.id }
        cards.keys.retainAll(ids)
        val inScope = all.filter { (if (templates) it.isTemplate else !it.isTemplate && it.archived == archive) && (scope == null || it.space == scope) }
        // Notes is in two tabs, notes and bookmarks, each with filters of its own: without a kind chosen, the notes
        val tab = if (mode == NotesMode.Notes) notesTab(prefs.filters.kind) else null
        val inTab = if (tab == null) inScope else inScope.filter { (it.type == NoteType.Bookmark) == (tab == NoteKind.Bookmarks) }
        // options don't disappear merely because another filter narrowed the results; a tab has its own tags
        val tags = inTab.flatMap { it.filterTags.map(String::lowercase) }
            .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
        val filters = (if (tab != null) prefs.filters.copy(kind = tab) else prefs.filters).keeping(spaceProjects.map { it.id.value }, tags)
        val projectFilter = if (templates) tProject else filters.project
        val activeTag = if (templates) tTag?.takeIf { it in tags } else filters.tag
        val visible = inTab.filter { n ->
            if (templates) (projectFilter == null || (n.projectId?.value ?: NO_PROJECT) == projectFilter) &&
                (activeTag == null || n.filterTags.any { it.equals(activeTag, true) }) else filters.matches(n)
        }
        // the filters kept are of a tab too: those of the bookmarks there, the others (of any kind, from before) here
        val savedHere = prefs.savedFilters.all
            .filter { tab == null || notesTab(it.filters.kind) == tab }
            .map { if (tab == null) it else it.copy(filters = it.filters.copy(kind = tab)) }
            .filter { it.filters.keeping(emptyList(), tags) == it.filters }
        // in the archive a pin doesn't count: it is kept for when the note comes back
        val pinned = if (archive || templates) emptyList() else visible.filter { it.pinned }.map(::card)
        return NotesUiState(
            isLoading = false, mode = mode, spaces = spaceList, space = space,
            newTemplateSpace = scope ?: prefs.currentSpace, projects = spaceProjects, projectNames = projectList.associate { it.id to it.name },
            projectIcons = projectList.associate { it.id to it.icon },
            tags = tags, filters = filters,
            projectFilter = projectFilter, activeTag = activeTag, pinned = pinned,
            savedFilters = savedHere,
            filterNames = prefs.savedFilters.all.map { it.name },
            others = (if (archive || templates) visible else visible.filter { !it.pinned }).map(::card),
            archivedCount = all.count { !it.isTemplate && it.archived }, navigation = prefs.navigation,
            spaceDots = prefs.spaceDots && mode == NotesMode.Notes,
            layout = prefs.layout,
        )
    }

    fun onAction(action: NotesAction) {
        val state = uiState.value
        when (action) {
            is NotesAction.ScopePicked -> if (mode == NotesMode.Templates) {
                saved[TEMPLATE_PROJECT] = null
                saved[TEMPLATE_TAG] = null
                saved[TEMPLATE_SPACE] = action.space?.value
            } else viewModelScope.launch { settings.showSpace(action.space) }
            is NotesAction.ProjectPicked ->
                if (mode == NotesMode.Templates) saved[TEMPLATE_PROJECT] = action.project
                else viewModelScope.launch { settings.setNoteFilters(state.filters.copy(project = action.project)) }
            is NotesAction.TagPicked ->
                if (mode == NotesMode.Templates) saved[TEMPLATE_TAG] = action.tag
                else viewModelScope.launch { settings.setNoteFilters(state.filters.copy(tag = action.tag)) }
            is NotesAction.FiltersChanged -> viewModelScope.launch { settings.setNoteFilters(action.filters) }
            is NotesAction.TabPicked -> viewModelScope.launch { settings.showNotesTab(action.tab) }
            is NotesAction.LayoutChanged -> viewModelScope.launch { settings.setNotesLayout(action.layout) }
            is NotesAction.SavedFilterPicked -> state.savedFilters.firstOrNull { it.id == action.id }?.let { picked ->
                // taken off, the tab stays
                val filters = if (picked == state.appliedFilter) NoteFilters(kind = state.filters.kind) else picked.filters
                viewModelScope.launch { settings.setNoteFilters(filters.copy(project = state.filters.project)) }
            }
            is NotesAction.FilterSaved -> {
                val filter = SavedNoteFilter(action.name, state.filters)
                viewModelScope.launch { settings.updateSavedNoteFilters { it.with(filter) } }
            }
            is NotesAction.SavedFilterRenamed -> viewModelScope.launch {
                settings.updateSavedNoteFilters { saved ->
                    saved.all.firstOrNull { it.id == action.id }?.let { saved.with(it.copy(name = action.name)) } ?: saved
                }
            }
            is NotesAction.SavedFilterDeleted -> appScope.launch {
                var deleted: IndexedValue<SavedNoteFilter>? = null
                settings.updateSavedNoteFilters { saved ->
                    deleted = saved.all.withIndex().firstOrNull { it.value.id == action.id }
                    saved.without(action.id)
                }
                deleted?.let { (at, filter) ->
                    messages.show("“${filter.name}” deleted", "Undo") { settings.updateSavedNoteFilters { it.with(filter, at) } }
                }
            }
            is NotesAction.SelectionToggled -> {
                val ids = selection.value
                val id = action.id.value
                saved[SELECTED] = ArrayList(if (id in ids) ids - id else ids + id)
            }
            NotesAction.SelectionCleared -> saved[SELECTED] = ArrayList<String>()
            NotesAction.ArchiveSelected -> onSelected { ids ->
                val archived = mode != NotesMode.Archive
                notes.archive(ids, archived)
                messages.show(noteCount(ids.size) + if (archived) " archived" else " back in Notes", "Undo") { notes.archive(ids, !archived) }
            }
            NotesAction.PinSelected -> {
                val pinned = !uiState.value.selectionPinned
                val wasPinned = uiState.value.pinned.map { it.id }.toSet()
                onSelected { ids ->
                    // only the notes that change: Undo leaves one already pinned as it was
                    val changing = ids.filter { (it in wasPinned) != pinned }
                    notes.pin(changing, pinned)
                    messages.show(noteCount(changing.size) + if (pinned) " pinned" else " unpinned", "Undo") { notes.pin(changing, !pinned) }
                }
            }
            NotesAction.DeleteSelected -> onSelected { ids ->
                val entries = notes.delete(ids)
                messages.show(noteCount(ids.size) + " deleted", "Undo") { if (trash.restore(entries) > 0) messages.show("Put back") }
            }
        }
    }

    /** Ends the selection and does [change] to what it held, in the app's scope: it must finish, whatever the screen does. */
    private fun onSelected(change: suspend (List<NoteId>) -> Unit) {
        val ids = uiState.value.selected.toList()
        saved[SELECTED] = ArrayList<String>()
        if (ids.isNotEmpty()) appScope.launch { change(ids) }
    }

    /**
     * The notes of a picked file (a .md or .pallino, or a zip of them with their pictures) into the space shown, or Add's
     * space with All. A backup is for Profile, where what it adds is confirmed first.
     */
    fun importFile(name: String, bytes: ByteArray) {
        val import = importPicked ?: return
        appScope.launch {
            val s = uiState.value
            val space = s.space ?: settings.getSettings().currentSpace?.let { id -> s.spaces.firstOrNull { it.id == id } } ?: s.spaces.firstOrNull()
                ?: return@launch
            when (val picked = import(name, bytes, space)) {
                is PickedFile.Message -> messages.show(picked.text)
                is PickedFile.BackupFound -> messages.show("This is a backup: add it from Profile → Import")
            }
        }
    }

    /** A picked file that can't be read. */
    fun importFailed() = messages.show("Couldn’t read the file")

    /**
     * A new note with the text of the photo at [uri], in the space shown (Add's space with All), its title taken from the
     * text: its id, to open; null when no text came, and the user is told why. The photo itself isn't kept.
     */
    suspend fun noteFromPhoto(uri: String): NoteId? {
        val read = readPhotoText ?: return null
        val s = uiState.value
        val space = s.space ?: settings.getSettings().currentSpace?.let { id -> s.spaces.firstOrNull { it.id == id } } ?: s.spaces.firstOrNull()
            ?: return null
        messages.show("Reading the photo…")
        val reading = read(uri)
        photoReadingMessage(reading)?.let { messages.show(it) }
        val text = (reading as? PhotoReading.Read)?.text ?: return null
        return notes.add(buildNote(space.id, "", text)).id
    }

    companion object {
        private const val TEMPLATE_SPACE = "templateSpace"
        private const val TEMPLATE_PROJECT = "templateProject"
        private const val TEMPLATE_TAG = "templateTag"
        private const val SELECTED = "selected"

        fun factory(container: AppContainer, mode: NotesMode) = viewModelFactory {
            initializer {
                NotesViewModel(
                    mode, container.notes, container.spaces, container.projects, container.settings, container.trash,
                    container.messages, container.appScope, createSavedStateHandle(), Dispatchers.Default,
                    container.transfer, container.attachments, container.readPhotoText,
                )
            }
        }
    }
}
