package com.gabriele.pallino.data.settings.store

import androidx.compose.runtime.snapshotFlow
import com.gabriele.pallino.data.AppStore
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.settings.NotesPreferences
import com.gabriele.pallino.data.settings.SearchPreferences
import com.gabriele.pallino.data.settings.SettingsRepository
import com.gabriele.pallino.logic.NoteFilters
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

    override fun observeNotesPreferences(): Flow<NotesPreferences> = snapshotFlow {
        NotesPreferences(
            space = if (store.sharedSpaceNavigation) store.sharedSpaceScope else store.notesSpace,
            filters = store.noteFilters, sharedNavigation = store.sharedSpaceNavigation, currentSpace = store.space,
            navigation = store.navigation,
        )
    }

    override suspend fun showNotesOf(space: SpaceId?) = withContext(main) {
        if (store.sharedSpaceNavigation) store.selectSpaceScope(space) else {
            if (store.notesSpace != space) store.noteFilters = store.noteFilters.forOtherSpace()
            store.notesSpace = space
        }
    }

    override suspend fun setNoteFilters(filters: NoteFilters) = withContext(main) { store.noteFilters = filters }
}
