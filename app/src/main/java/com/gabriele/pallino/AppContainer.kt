package com.gabriele.pallino

import com.gabriele.pallino.data.AppStore
import com.gabriele.pallino.data.meetings.MeetingRepository
import com.gabriele.pallino.data.meetings.store.StoreMeetingRepository
import com.gabriele.pallino.data.notes.NoteRepository
import com.gabriele.pallino.data.notes.store.StoreNoteRepository
import com.gabriele.pallino.data.places.PlaceRepository
import com.gabriele.pallino.data.places.store.StorePlaceRepository
import com.gabriele.pallino.data.projects.ProjectRepository
import com.gabriele.pallino.data.projects.store.StoreProjectRepository
import com.gabriele.pallino.data.settings.SettingsRepository
import com.gabriele.pallino.data.store.SnapshotNotifications
import com.gabriele.pallino.data.settings.store.StoreSettingsRepository
import com.gabriele.pallino.data.spaces.SpaceRepository
import com.gabriele.pallino.data.spaces.store.StoreSpaceRepository
import com.gabriele.pallino.data.tasks.TaskRepository
import com.gabriele.pallino.data.tasks.store.StoreTaskRepository
import com.gabriele.pallino.data.time.TodayRepository
import com.gabriele.pallino.data.time.store.StoreTodayRepository
import com.gabriele.pallino.data.transfer.TransferRepository
import com.gabriele.pallino.data.transfer.store.StoreTransferRepository
import com.gabriele.pallino.data.trash.TrashRepository
import com.gabriele.pallino.data.trash.store.StoreTrashRepository
import com.gabriele.pallino.logic.search.ObserveSearchData
import com.gabriele.pallino.ui.common.Messages
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * One instance of each repository for the whole process, and the use cases built on them: what ViewModels and
 * receivers get. Each repository is an interface; today's implementations work on the [AppStore] the screens not yet
 * moved still use, so that both always see the same data.
 */
class AppContainer(store: AppStore) {
    /** For work that must finish even when the screen that started it is gone (a deletion, then Back). */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val tasks: TaskRepository = StoreTaskRepository(store)
    val notes: NoteRepository = StoreNoteRepository(store)
    val spaces: SpaceRepository = StoreSpaceRepository(store)
    val projects: ProjectRepository = StoreProjectRepository(store)
    val places: PlaceRepository = StorePlaceRepository(store)
    val trash: TrashRepository = StoreTrashRepository(store)
    val settings: SettingsRepository = StoreSettingsRepository(store)
    val meetings: MeetingRepository = StoreMeetingRepository(store)
    val transfer: TransferRepository = StoreTransferRepository(store)
    val today: TodayRepository = StoreTodayRepository(store)

    /** The toasts ViewModels post; the root of the UI shows them. */
    val messages = Messages(appScope)

    val observeSearchData = ObserveSearchData(tasks, notes, spaces, settings, today)

    init {
        // the adapters' flows also move with no screen open (a reminder's Done, an alarm)
        SnapshotNotifications.start()
    }
}
