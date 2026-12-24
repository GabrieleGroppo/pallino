package me.pallino.ui.pool

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.pallino.AppContainer
import me.pallino.data.Note
import me.pallino.data.NoteId
import me.pallino.data.ProjectId
import me.pallino.data.SpaceId
import me.pallino.data.notes.NoteHeader
import me.pallino.data.notes.NoteRepository
import me.pallino.data.projects.ProjectRepository
import me.pallino.data.settings.SavedNoteFilter
import me.pallino.data.settings.SettingsRepository
import me.pallino.data.time.TodayRepository
import me.pallino.logic.NoteFilters
import me.pallino.logic.notes.projectsOfNote
import me.pallino.logic.pool.NoteWhen
import me.pallino.logic.pool.PoolFinding
import me.pallino.logic.pool.byWhen
import me.pallino.logic.pool.placeOf
import me.pallino.logic.pool.wordsOf
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.ZoneId
import me.pallino.ui.common.Messages

/** The notes written at one time. */
data class PoolNotesSection(val at: NoteWhen, val notes: List<PoolNoteUi>)

data class PoolNotesUiState(
    val isLoading: Boolean = true,
    val sections: List<PoolNotesSection> = emptyList(),
    /** What is looked for on the line, in place of the sections; null while nothing is. */
    val found: List<PoolNoteUi>? = null,
    val kind: PoolFinding.Kind = PoolFinding.Kind.Nothing,
    /** The words looked for, folded. */
    val words: List<String> = emptyList(),
    val today: LocalDate = LocalDate.ofEpochDay(0),
    /** What they are narrowed to besides their space and project, while the app is open, and what of it the user kept. */
    val filters: NoteFilters = NoteFilters(),
    val savedFilters: List<SavedNoteFilter> = emptyList(),
    /** The projects with notes here. */
    val projects: Set<ProjectId> = emptySet(),
) {
    val count: Int get() = sections.sumOf { it.notes.size }
}

sealed interface PoolNotesAction {
    /** What the pool shows: a space, a project (one "#" can be several), or everything. */
    data class Narrowed(val space: SpaceId?, val projects: Set<ProjectId>?) : PoolNotesAction
    /** What is written on the line: its [words], in the projects its "#" may be. */
    data class LookedFor(val words: List<String>, val projects: Set<ProjectId>?) : PoolNotesAction
    data class FiltersPut(val change: (NoteFilters) -> NoteFilters) : PoolNotesAction {
        constructor(filters: NoteFilters) : this({ filters })
    }
    /** Keeps the filters there are now as [name], in the place of the ones with that name. */
    data class FilterKept(val name: String) : PoolNotesAction
    data class FilterRenamed(val id: String, val name: String) : PoolNotesAction
    data class FilterDeleted(val id: String) : PoolNotesAction
    /** Nothing is written any more. */
    data object Left : PoolNotesAction
}

/**
 * The notes beside the tasks: the last written first. The ones archived and the templates saved, which have no page of
 * their own any more, are only found by their words, after the others. The line is the pool's.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PoolNotesViewModel(
    private val notes: NoteRepository, projects: ProjectRepository, private val settings: SettingsRepository, today: TodayRepository, private val messages: Messages, private val zone: ZoneId = ZoneId.systemDefault(), dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private val narrowed = MutableStateFlow(PoolNotesAction.Narrowed(null, null))
    private val lookedFor = MutableStateFlow<PoolNotesAction.LookedFor?>(null)

    private val filters = MutableStateFlow(NoteFilters())

    private data class Chosen(val filters: NoteFilters, val saved: List<SavedNoteFilter>)
    private val chosen = combine(filters, settings.observeNotesPreferences().map { it.savedFilters.all }.distinctUntilChanged(), ::Chosen)

    private class Listed(val header: NoteHeader, val row: PoolNoteUi, val projects: Set<ProjectId>) {
        val putAway: Boolean get() = header.archived || header.isTemplate
    }

    /** A note's text, its words worked out once and kept while one goes on typing. */
    private class Text(note: Note) {
        val words = wordsOf(note.title + "\n" + note.body)
        val body = note.body
    }

    private val listed = combine(notes.observeNoteHeaders(), projects.observeProjects(), today.observeToday()) { all, p, day ->
        day to all.map { n ->
            val own = projectsOfNote(n.space, n.projectId, n.tags, p)
            Listed(n, poolNoteUi(n, own), own.mapTo(mutableSetOf()) { it.id })
        }
    }

    /** The whole texts: read only while something is looked for. */
    private val texts = lookedFor.map { it != null }.distinctUntilChanged().flatMapLatest { looking ->
        if (looking) notes.observeNotes().map { all -> all.associate { it.id to Text(it) } } else flowOf(emptyMap())
    }

    val uiState: StateFlow<PoolNotesUiState> = combine(listed, narrowed, lookedFor, texts, chosen) { (day, all), at, asked, texts, only ->
        val there = all.filter { n -> (at.space == null || n.header.space == at.space) && (at.projects == null || n.projects.any(at.projects::contains)) }
        if (asked != null) return@combine find(asked, there, all, texts::get, day)
        val here = there.filterNot { it.putAway }
        val shown = here.filter { only.filters.matches(it.header) }
        val rows = shown.associate { it.header.id to it.row }
        PoolNotesUiState(
            isLoading = false, sections = shown.map { it.header }.byWhen(day, zone).map { (time, l) -> PoolNotesSection(time, l.map { rows.getValue(it.id) }) }, today = day,
            filters = only.filters, savedFilters = only.saved, projects = here.flatMapTo(mutableSetOf()) { it.projects },
        )
    }.flowOn(dispatcher).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PoolNotesUiState())

    /** The notes with all the words, where one is or, with none there, anywhere; the ones with them in their first line first. */
    private fun find(asked: PoolNotesAction.LookedFor, here: List<Listed>, all: List<Listed>, textOf: (NoteId) -> Text?, today: LocalDate): PoolNotesUiState {
        fun has(n: Listed): Boolean {
            if (asked.projects != null && n.projects.none(asked.projects::contains)) return false
            if (asked.words.isEmpty()) return !n.putAway
            // while the texts are being read, what the list has of them
            val words = textOf(n.header.id)?.words ?: wordsOf(n.header.title + "\n" + n.header.preview)
            return asked.words.all { a -> words.any { it.startsWith(a) } }
        }
        fun missing(n: Listed) = asked.words.count { placeOf(it, n.row.title) == null }
        val everywhere = all.filter(::has)
        // one put away here doesn't stand for the others elsewhere
        val hits = here.filter(::has).takeUnless { l -> l.all { it.putAway } && everywhere.any { !it.putAway } }.orEmpty()
        val shown = hits.ifEmpty { everywhere }.sortedWith(compareBy<Listed> { it.putAway }.thenBy(::missing).thenByDescending { it.header.updatedAt ?: it.header.createdAt })
        return PoolNotesUiState(
            isLoading = false, words = asked.words, today = today,
            // the line of the text that has the words, when the first doesn't
            found = shown.map { n -> if (missing(n) == 0) n.row else textOf(n.header.id)?.let { lineWith(asked.words, it.body) }?.let { n.row.copy(text = it) } ?: n.row },
            kind = if (hits.isNotEmpty()) PoolFinding.Kind.Here else if (everywhere.isNotEmpty()) PoolFinding.Kind.Elsewhere else PoolFinding.Kind.Nothing,
        )
    }

    private fun lineWith(words: List<String>, body: String): String? = body.lineSequence().firstOrNull { l -> words.any { placeOf(it, l) != null } }?.trim()

    fun onAction(action: PoolNotesAction) {
        when (action) {
            is PoolNotesAction.Narrowed -> narrowed.value = action
            is PoolNotesAction.LookedFor -> lookedFor.value = action
            is PoolNotesAction.FiltersPut -> filters.update(action.change)
            is PoolNotesAction.FilterKept -> filters.value.let { now -> viewModelScope.launch { settings.updateSavedNoteFilters { it.with(SavedNoteFilter(action.name, now)) } } }
            is PoolNotesAction.FilterRenamed -> viewModelScope.launch {
                settings.updateSavedNoteFilters { kept -> kept.all.firstOrNull { it.id == action.id }?.let { kept.with(it.copy(name = action.name)) } ?: kept }
            }
            is PoolNotesAction.FilterDeleted -> viewModelScope.launch {
                var gone: IndexedValue<SavedNoteFilter>? = null
                settings.updateSavedNoteFilters { kept ->
                    gone = kept.all.withIndex().firstOrNull { it.value.id == action.id }
                    kept.without(action.id)
                }
                gone?.let { (at, filter) -> messages.show("“${filter.name}” deleted", "Undo") { settings.updateSavedNoteFilters { it.with(filter, at) } } }
            }
            PoolNotesAction.Left -> lookedFor.value = null
        }
    }

    companion object {
        fun factory(container: AppContainer) = viewModelFactory {
            initializer { PoolNotesViewModel(container.notes, container.projects, container.settings, container.today, container.messages) }
        }
    }
}
