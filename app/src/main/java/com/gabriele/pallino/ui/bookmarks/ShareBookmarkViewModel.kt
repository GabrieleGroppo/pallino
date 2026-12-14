package com.gabriele.pallino.ui.bookmarks

import com.gabriele.pallino.data.settings.AppTheme
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.gabriele.pallino.AppContainer
import com.gabriele.pallino.data.*
import com.gabriele.pallino.data.bookmarks.*
import com.gabriele.pallino.data.notes.NoteRepository
import com.gabriele.pallino.data.projects.ProjectRepository
import com.gabriele.pallino.data.settings.SettingsRepository
import com.gabriele.pallino.data.settings.ColourMode
import com.gabriele.pallino.data.spaces.SpaceRepository
import com.gabriele.pallino.logic.bookmarks.BookmarkMarkdown
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class ShareBookmarkUiState(
    val isLoading: Boolean = true,
    val spaces: List<Space> = emptyList(),
    val spaceId: SpaceId? = null,
    /** Every space's projects; the chosen space's are [spaceProjects]. */
    val projects: List<Project> = emptyList(),
    /** The project picked, if any: kept only while it is in the chosen space. */
    val projectId: ProjectId? = null,
    val url: String = "",
    val title: String = "",
    val notes: String = "",
    val preview: BookmarkPreview? = null,
    val loadingPreview: Boolean = false,
    val previewProblem: Boolean = false,
    val saving: Boolean = false,
    val savedIn: String? = null,
    val error: String? = null,
    val theme: ThemeMode = ThemeMode.System,
    val colour: ColourMode = ColourMode.Default,
    val appTheme: AppTheme = AppTheme.Default,
) {
    val space: Space? get() = spaces.firstOrNull { it.id == spaceId }
    val spaceProjects: List<Project> get() = projects.filter { it.space == spaceId }
    val project: Project? get() = spaceProjects.firstOrNull { it.id == projectId }
    val canSave: Boolean get() = !isLoading && !saving && savedIn == null && space != null && BookmarkMarkdown.url(url) != null
}

sealed interface ShareBookmarkAction {
    data class UrlChanged(val text: String) : ShareBookmarkAction
    data class TitleChanged(val text: String) : ShareBookmarkAction
    data class NotesChanged(val text: String) : ShareBookmarkAction
    /** Another space: a project picked in the one before is dropped. */
    data class SpacePicked(val id: SpaceId) : ShareBookmarkAction
    /** One of the space's projects, or none. */
    data class ProjectPicked(val id: ProjectId?) : ShareBookmarkAction
    /** The link was pasted or left: its preview, if it looks complete and has none yet. */
    data object UrlLeft : ShareBookmarkAction
    /** A tap for the preview, or to try it again. */
    data object LoadPreview : ShareBookmarkAction
    data object Save : ShareBookmarkAction
}

/** A share has its own draft and scope; visiting it never replaces what is being written on Add. */
class ShareBookmarkViewModel(
    initial: SharedBookmark,
    private val saved: SavedStateHandle,
    private val notes: NoteRepository,
    private val spaces: SpaceRepository,
    settings: SettingsRepository,
    private val previews: BookmarkPreviewRepository,
    projects: ProjectRepository,
) : ViewModel() {
    private val state = MutableStateFlow(ShareBookmarkUiState(
        url = saved["url"] ?: initial.url, title = saved["title"] ?: initial.title, notes = saved["notes"] ?: initial.notes,
        spaceId = saved.get<String>("space")?.let(::SpaceId), projectId = saved.get<String>("project")?.let(::ProjectId),
        savedIn = saved["done"],
    ))
    val uiState: StateFlow<ShareBookmarkUiState> = state.asStateFlow()
    private var previewJob: Job? = null

    init {
        rememberDraft()
        viewModelScope.launch {
            combine(spaces.observeSpaces(), settings.observeSettings(), projects.observeProjects(), ::Triple).collect { (available, preferences, all) ->
                val selected = state.value.spaceId ?: available.firstOrNull { it.id == preferences.currentSpace }?.id ?: available.firstOrNull()?.id
                state.update {
                    it.copy(isLoading = false, spaces = available, spaceId = selected, projects = all, theme = preferences.theme, colour = preferences.colour, appTheme = preferences.appTheme)
                }
                rememberDraft()
            }
        }
        if (state.value.savedIn == null) loadPreview()
    }

    fun onAction(action: ShareBookmarkAction) {
        val current = state.value
        if (current.saving || current.savedIn != null) return
        when (action) {
            // nothing is asked of the site while the link is typed
            is ShareBookmarkAction.UrlChanged -> if (action.text != current.url) {
                previewJob?.cancel()
                previewJob = null
                state.update { it.copy(url = action.text, preview = null, loadingPreview = false, previewProblem = false, error = null) }
            }
            is ShareBookmarkAction.TitleChanged -> state.update { it.copy(title = action.text) }
            is ShareBookmarkAction.NotesChanged -> state.update { it.copy(notes = action.text) }
            is ShareBookmarkAction.SpacePicked -> if (current.spaces.any { it.id == action.id } && action.id != current.spaceId) {
                state.update { it.copy(spaceId = action.id, projectId = null, error = null) }
            }
            is ShareBookmarkAction.ProjectPicked -> if (action.id == null || current.spaceProjects.any { it.id == action.id }) {
                state.update { it.copy(projectId = action.id) }
            }
            // a preview job is this link's (a new link drops it): asked already, it isn't asked again
            ShareBookmarkAction.UrlLeft -> if (previewJob == null && BookmarkMarkdown.url(current.url)?.let(BookmarkMarkdown::looksComplete) == true) {
                loadPreview()
            }
            ShareBookmarkAction.LoadPreview -> loadPreview()
            ShareBookmarkAction.Save -> save()
        }
        rememberDraft()
    }

    private fun rememberDraft() {
        val s = state.value
        saved["url"] = s.url
        saved["title"] = s.title
        saved["notes"] = s.notes
        saved["space"] = s.spaceId?.value
        saved["project"] = s.projectId?.value
    }

    private fun loadPreview() {
        previewJob?.cancel()
        val url = BookmarkMarkdown.url(state.value.url)
        state.update { it.copy(preview = null, loadingPreview = url != null, previewProblem = false) }
        if (url == null) return
        previewJob = viewModelScope.launch {
            val page = try { previews.preview(url) } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
            ensureActive()
            state.update { it.copy(preview = page, loadingPreview = false, previewProblem = page == null) }
        }
    }

    private fun save() {
        val s = state.value
        if (!s.canSave) return
        val space = s.space ?: return
        val url = BookmarkMarkdown.url(s.url) ?: return
        // Save promptly even if the page is offline or its preview is still loading.
        val page = (s.preview ?: BookmarkPreview(url, url)).let { it.copy(title = s.title.trim().ifBlank { it.title }) }
        state.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            try {
                if (spaces.getSpaces().none { it.id == space.id }) {
                    state.update { it.copy(saving = false, error = "Choose an available space") }
                    return@launch
                }
                notes.add(Note(NoteId.new(), space.id, page.title, BookmarkMarkdown.write(page, s.notes), type = NoteType.Bookmark, projectId = s.project?.id))
                saved["done"] = space.name
                state.update { it.copy(saving = false, savedIn = space.name) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                state.update { it.copy(saving = false, error = "Could not save the bookmark. Try again.") }
            }
        }
    }

    companion object {
        fun factory(container: AppContainer, initial: SharedBookmark) = viewModelFactory {
            initializer { ShareBookmarkViewModel(initial, createSavedStateHandle(), container.notes, container.spaces, container.settings, container.bookmarkPreviews, container.projects) }
        }
    }
}
