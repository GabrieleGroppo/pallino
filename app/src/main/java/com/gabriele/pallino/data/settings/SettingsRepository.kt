package com.gabriele.pallino.data.settings

import com.gabriele.pallino.data.NavigationPreferences
import kotlinx.coroutines.flow.Flow

/** What Search remembers: the last searches, and the order of the navigation bar it draws. */
data class SearchPreferences(
    val recentSearches: List<String> = emptyList(),
    val navigation: NavigationPreferences = NavigationPreferences(),
)

/** The user's preferences. Grows with the screens that move to it. */
interface SettingsRepository {
    fun observeSearchPreferences(): Flow<SearchPreferences>

    /** Puts [query] first among the recent searches (the last three, no repeats); a blank one is ignored. */
    suspend fun recordSearch(query: String)
}
