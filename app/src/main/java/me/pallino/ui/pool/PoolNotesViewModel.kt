package me.pallino.ui.pool

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import me.pallino.AppContainer
import me.pallino.data.Note
import me.pallino.data.NoteId
import me.pallino.data.ProjectId
import me.pallino.data.SpaceId
import me.pallino.data.notes.NoteHeader
import me.pallino.data.notes.NoteRepository
import me.pallino.data.projects.ProjectRepository
import me.pallino.data.settings.SettingsRepository
import me.pallino.data.spaces.SpaceRepository
import me.pallino.data.time.TodayRepository
import me.pallino.logic.notes.dayNoteTitle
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
    /** What they are narrowed to, and what they can be here: only what would leave some. */
    val filter: NoteFilter? = null,
    val filters: List<NoteFilter> = emptyList(),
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
    /** Only some of them, or all again with the one chosen. */
    data class Filtered(val filter: NoteFilter) : PoolNotesAction
    /** Nothing is written any more. */
    data object Left : PoolNotesAction
}

/** The notes beside the tasks: the last written first, without the archived ones and the templates. The line is the pool's. */
@OptIn(ExperimentalCoroutinesApi::class)
class PoolNotesViewModel(
    private val notes: NoteRepository, projects: ProjectRepository, private val spaces: SpaceRepository, private val settings: SettingsRepository, private val today: TodayRepository, private val zone: ZoneId = ZoneId.systemDefault(), dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private val narrowed = MutableStateFlow(PoolNotesAction.Narrowed(null, null))
    private val lookedFor = MutableStateFlow<PoolNotesAction.LookedFor?>(null)

    private val filter = MutableStateFlow<NoteFilter?>(null)
    private val making = Mutex()

    private class Listed(val header: NoteHeader, val row: PoolNoteUi, val projects: Set<ProjectId>)

    /** A note's text, its words worked out once and kept while one goes on typing. */
    private class Text(note: Note) {
        val words = wordsOf(note.title + "\n" + note.body)
        val body = note.body
    }

    private val listed = combine(notes.observeNoteHeaders(), projects.observeProjects(), today.observeToday()) { all, p, day ->
        day to all.filter { !it.archived && !it.isTemplate }.map { n ->
            val own = projectsOfNote(n.space, n.projectId, n.tags, p)
            Listed(n, poolNoteUi(n, own, day), own.mapTo(mutableSetOf()) { it.id })
        }
    }

    /** The whole texts: read only while something is looked for. */
    private val texts = lookedFor.map { it != null }.distinctUntilChanged().flatMapLatest { looking ->
        if (looking) notes.observeNotes().map { all -> all.associate { it.id to Text(it) } } else flowOf(emptyMap())
    }

    val uiState: StateFlow<PoolNotesUiState> = combine(listed, narrowed, lookedFor, texts, filter) { (day, all), at, asked, texts, only ->
        val here = all.filter { n -> (at.space == null || n.header.space == at.space) && (at.projects == null || n.projects.any(at.projects::contains)) }
        if (asked != null) return@combine find(asked, here, all, texts::get, day)
        val filters = NoteFilter.entries.filter { f -> here.any { f.takes(it.header) } }
        // the one chosen has none here: all of them, and it is there again where it has some
        val on = only?.takeIf { it in filters }
        val shown = if (on == null) here else here.filter { on.takes(it.header) }
        val rows = shown.associate { it.header.id to it.row }
        PoolNotesUiState(
            isLoading = false, sections = shown.map { it.header }.byWhen(day, zone).map { (time, l) -> PoolNotesSection(time, l.map { rows.getValue(it.id) }) }, today = day,
            filter = on, filters = filters, projects = here.flatMapTo(mutableSetOf()) { it.projects },
        )
    }.flowOn(dispatcher).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PoolNotesUiState())

    /** The notes with all the words, where one is or, with none there, anywhere; the ones with them in their first line first. */
    private fun find(asked: PoolNotesAction.LookedFor, here: List<Listed>, all: List<Listed>, textOf: (NoteId) -> Text?, today: LocalDate): PoolNotesUiState {
        fun has(n: Listed): Boolean {
            if (asked.projects != null && n.projects.none(asked.projects::contains)) return false
            if (asked.words.isEmpty()) return true
            // while the texts are being read, what the list has of them
            val words = textOf(n.header.id)?.words ?: wordsOf(n.header.title + "\n" + n.header.preview)
            return asked.words.all { a -> words.any { it.startsWith(a) } }
        }
        fun missing(n: Listed) = asked.words.count { placeOf(it, n.row.title) == null }
        val everywhere = all.filter(::has)
        val hits = here.filter(::has)
        val shown = hits.ifEmpty { everywhere }.sortedWith(compareBy<Listed>(::missing).thenByDescending { it.header.updatedAt ?: it.header.createdAt })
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
            is PoolNotesAction.Filtered -> filter.value = action.filter.takeUnless { it == uiState.value.filter }
            PoolNotesAction.Left -> lookedFor.value = null
        }
    }

    /**
     * The note of today, made if it isn't there: one for the day, whatever space is shown. A new one goes in the space
     * shown, the usual one or the first, but never by itself where others would see it. Null with no space to put it in.
     */
    suspend fun dayNote(): NoteId? = making.withLock {
        val title = dayNoteTitle(today.observeToday().first())
        val all = spaces.observeSpaces().first()
        val own = all.filter { it.people.isEmpty() }.map { it.id }
        val there = notes.observeNoteHeaders().first().filter { it.title == title && !it.archived && !it.isTemplate }
        (there.firstOrNull { it.space in own } ?: there.firstOrNull())?.let { return@withLock it.id }
        val space = listOf(narrowed.value.space, settings.observeCapturePreferences().first().currentSpace).firstOrNull { it in own } ?: own.firstOrNull() ?: all.firstOrNull()?.id
        space?.let { notes.add(Note(NoteId.new(), it, title, "")).id }
    }

    companion object {
        fun factory(container: AppContainer) = viewModelFactory {
            initializer { PoolNotesViewModel(container.notes, container.projects, container.spaces, container.settings, container.today) }
        }
    }
}
