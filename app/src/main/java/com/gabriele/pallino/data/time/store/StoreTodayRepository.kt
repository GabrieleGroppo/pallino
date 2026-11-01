package com.gabriele.pallino.data.time.store

import androidx.compose.runtime.snapshotFlow
import com.gabriele.pallino.data.AppStore
import com.gabriele.pallino.data.time.TodayRepository
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/** [TodayRepository] on the [AppStore]'s day, which the activity moves on when it comes back. */
class StoreTodayRepository(private val store: AppStore) : TodayRepository {
    override fun observeToday(): Flow<LocalDate> = snapshotFlow { store.today }
}
