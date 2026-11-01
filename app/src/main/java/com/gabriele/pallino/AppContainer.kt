package com.gabriele.pallino

import com.gabriele.pallino.data.AppStore
import com.gabriele.pallino.data.notes.NoteRepository
import com.gabriele.pallino.data.notes.store.StoreNoteRepository
import com.gabriele.pallino.data.settings.SettingsRepository
import com.gabriele.pallino.data.settings.store.StoreSettingsRepository
import com.gabriele.pallino.data.spaces.SpaceRepository
import com.gabriele.pallino.data.spaces.store.StoreSpaceRepository
import com.gabriele.pallino.data.tasks.TaskRepository
import com.gabriele.pallino.data.tasks.store.StoreTaskRepository
import com.gabriele.pallino.data.time.TodayRepository
import com.gabriele.pallino.data.time.store.StoreTodayRepository
import com.gabriele.pallino.logic.search.ObserveSearchData

/**
 * One instance of each repository for the whole process, and the use cases built on them: what ViewModels and
 * receivers get. Each repository is an interface; today's implementations work on the [AppStore] the screens not yet
 * moved still use, so that both always see the same data.
 */
class AppContainer(store: AppStore) {
    val tasks: TaskRepository = StoreTaskRepository(store)
    val notes: NoteRepository = StoreNoteRepository(store)
    val spaces: SpaceRepository = StoreSpaceRepository()
    val settings: SettingsRepository = StoreSettingsRepository(store)
    val today: TodayRepository = StoreTodayRepository(store)

    val observeSearchData = ObserveSearchData(tasks, notes, spaces, settings, today)
}
