package com.gabriele.pallino.data.settings.store

import androidx.compose.runtime.snapshotFlow
import com.gabriele.pallino.data.AppStore
import com.gabriele.pallino.data.settings.SearchPreferences
import com.gabriele.pallino.data.settings.SettingsRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * [SettingsRepository] on the [AppStore]. Its writes run on the main thread, where the screens not yet moved change
 * the same store.
 */
class StoreSettingsRepository(
    private val store: AppStore,
    private val main: CoroutineDispatcher = Dispatchers.Main.immediate,
) : SettingsRepository {
    override fun observeSearchPreferences(): Flow<SearchPreferences> =
        snapshotFlow { SearchPreferences(store.recentSearches.toList(), store.navigation) }

    override suspend fun recordSearch(query: String) = withContext(main) { store.recordSearch(query) }
}
