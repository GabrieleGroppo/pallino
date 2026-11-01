package com.gabriele.pallino.data.settings.store

import androidx.compose.runtime.snapshotFlow
import com.gabriele.pallino.data.AppStore
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.settings.CapturePreferences
import com.gabriele.pallino.data.settings.NotesPreferences
import com.gabriele.pallino.data.settings.SearchPreferences
import com.gabriele.pallino.data.settings.SettingsRepository
import com.gabriele.pallino.data.settings.TasksPreferences
import com.gabriele.pallino.logic.NoteFilters
import com.gabriele.pallino.logic.TaskFilters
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

    override fun observeTasksPreferences(): Flow<TasksPreferences> = snapshotFlow {
        TasksPreferences(
            space = store.tasksSpace, filters = store.taskFilters, sharedNavigation = store.sharedSpaceNavigation,
            swipeRight = store.swipeRight, swipeLeft = store.swipeLeft, reminderLead = store.reminderLead,
            initials = store.initials, navigation = store.navigation,
        )
    }

    override suspend fun showTasksOf(space: SpaceId?) = withContext(main) {
        if (store.sharedSpaceNavigation) store.selectSpaceScope(space) else {
            if (store.tasksSpace != space) store.taskFilters = store.taskFilters.forOtherSpace()
            store.tasksSpace = space
        }
    }

    override suspend fun setTaskFilters(filters: TaskFilters) = withContext(main) { store.taskFilters = filters }

    override fun observeCapturePreferences(): Flow<CapturePreferences> = snapshotFlow {
        CapturePreferences(
            currentSpace = store.space, sharedNavigation = store.sharedSpaceNavigation, keyboardBar = store.showKeyboardBar,
            addTiles = store.showAddTiles, meetingTasks = store.meetingTasks, meetingMinutes = store.meetingMinutes,
            cloudConnected = store.cloudConnected, speechLanguage = store.speechLanguage, firstName = store.firstName,
            initials = store.initials, navigation = store.navigation,
        )
    }

    override suspend fun setCurrentSpace(space: SpaceId) = withContext(main) { store.space = space }

    override suspend fun setMeetingTasks(on: Boolean) = withContext(main) { store.meetingTasks = on }

    override suspend fun setMeetingMinutes(on: Boolean) = withContext(main) { store.meetingMinutes = on }
}
