package com.gabriele.pallino.data.time.store

import androidx.compose.runtime.snapshotFlow
import com.gabriele.pallino.data.AppStore
import com.gabriele.pallino.data.time.TodayRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** [TodayRepository] on the [AppStore]'s day, which the activity moves on when it comes back. */
class StoreTodayRepository(
    private val store: AppStore,
    private val main: CoroutineDispatcher = Dispatchers.Main.immediate,
) : TodayRepository {
    override fun observeToday(): Flow<LocalDate> = snapshotFlow { store.today }
    override suspend fun refresh(day: LocalDate?) = withContext(main) { if (day == null) store.refreshToday() else store.refreshToday(day) }
}
