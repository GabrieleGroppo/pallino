package com.gabriele.pallino.data

import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.Flow

/** Transitional boundaries: all reads and writes still use the existing store and its persistence rules. */
interface TaskRepository {
    fun current(): List<Task>
    val changes: Flow<List<Task>>
    fun add(task: Task): Task
    fun update(task: Task)
    fun delete(id: TaskId): Long?
}

interface NoteRepository {
    fun current(): List<Note>
    val changes: Flow<List<Note>>
    fun add(note: Note): Note
    fun update(note: Note)
    fun delete(id: NoteId): Long?
}

interface SpaceRepository {
    fun current(): List<Space>
    val changes: Flow<List<Space>>
    fun add(name: String, palette: Int): SpaceId
    fun update(id: SpaceId, space: Space): Boolean
    fun delete(id: SpaceId, moveTo: SpaceId? = null): Boolean
}

/** Preferences required by the first migrated screen; other preferences will move with their screens. */
data class SearchPreferences(
    val recentSearches: List<String> = emptyList(),
    val navigation: NavigationPreferences = NavigationPreferences(),
)

interface SettingsRepository {
    fun current(): SearchPreferences
    val changes: Flow<SearchPreferences>
    fun recordSearch(query: String)
}

data class SearchData(
    val tasks: List<Task>, val notes: List<Note>, val spaces: List<Space>, val preferences: SearchPreferences,
)

interface SearchRepository {
    fun current(): SearchData
    val changes: Flow<SearchData>
    fun recordSearch(query: String)
}

/** One process-wide set of adapters. No adapter owns another mutable copy of application data. */
class AppRepositories(store: AppStore) {
    val tasks: TaskRepository = object : TaskRepository {
        override fun current() = store.tasks.toList()
        override val changes = snapshotFlow { current() }
        override fun add(task: Task) = store.addTask(task)
        override fun update(task: Task) = store.updateTask(task)
        override fun delete(id: TaskId) = store.deleteTask(id)
    }
    val notes: NoteRepository = object : NoteRepository {
        override fun current() = store.notes.toList()
        override val changes = snapshotFlow { current() }
        override fun add(note: Note) = store.addNote(note)
        override fun update(note: Note) = store.updateNote(note)
        override fun delete(id: NoteId) = store.deleteNote(id)
    }
    val spaces: SpaceRepository = object : SpaceRepository {
        override fun current() = Spaces.toList()
        override val changes = snapshotFlow { current() }
        override fun add(name: String, palette: Int) = store.addSpace(name, palette)
        override fun update(id: SpaceId, space: Space) = store.updateSpace(id, space)
        override fun delete(id: SpaceId, moveTo: SpaceId?) = store.deleteSpace(id, moveTo)
    }
    val settings: SettingsRepository = object : SettingsRepository {
        override fun current() = SearchPreferences(store.recentSearches.toList(), store.navigation)
        override val changes = snapshotFlow { current() }
        override fun recordSearch(query: String) = store.recordSearch(query)
    }
    // Read related collections in one snapshot, including when deleting/moving a space renumbers its items.
    val search: SearchRepository = object : SearchRepository {
        override fun current() = SearchData(tasks.current(), notes.current(), spaces.current(), settings.current())
        override val changes = snapshotFlow { current() }
        override fun recordSearch(query: String) = settings.recordSearch(query)
    }
}
