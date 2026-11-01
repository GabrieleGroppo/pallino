package com.gabriele.pallino.data.settings

import com.gabriele.pallino.data.NavigationPreferences
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.logic.NoteFilters
import kotlinx.coroutines.flow.Flow

/** What Search remembers: the last searches, and the order of the navigation bar it draws. */
data class SearchPreferences(
    val recentSearches: List<String> = emptyList(),
    val navigation: NavigationPreferences = NavigationPreferences(),
)

/**
 * How Notes and its archive were left: the space shown ([space], null for all) and the filters. With the shared space
 * navigation ([sharedNavigation]) the space is the one of every overview. [currentSpace] is Add's.
 */
data class NotesPreferences(
    val space: SpaceId? = null,
    val filters: NoteFilters = NoteFilters(),
    val sharedNavigation: Boolean = false,
    val currentSpace: SpaceId? = null,
    val navigation: NavigationPreferences = NavigationPreferences(),
)

/** The user's preferences. Grows with the screens that move to it. */
interface SettingsRepository {
    fun observeSearchPreferences(): Flow<SearchPreferences>

    /** Puts [query] first among the recent searches (the last three, no repeats); a blank one is ignored. */
    suspend fun recordSearch(query: String)

    fun observeNotesPreferences(): Flow<NotesPreferences>

    /**
     * Shows [space] in Notes (null: all of them), or in every overview with the shared navigation. A project or a tag
     * chosen in the filters belongs to the space it was picked in, so it goes back to any.
     */
    suspend fun showNotesOf(space: SpaceId?)

    suspend fun setNoteFilters(filters: NoteFilters)
}
