package com.gabriele.pallino.data.trash.store

import androidx.compose.runtime.snapshotFlow
import com.gabriele.pallino.data.AppStore
import com.gabriele.pallino.data.Trashed
import com.gabriele.pallino.data.trash.TrashRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/** [TrashRepository] on the [AppStore]. */
class StoreTrashRepository(
    private val store: AppStore,
    private val main: CoroutineDispatcher = Dispatchers.Main.immediate,
) : TrashRepository {
    override fun observeTrash(): Flow<List<Trashed>> = snapshotFlow { store.trash.toList() }
    override suspend fun restore(id: Long) = withContext(main) { store.restore(id) }
    override suspend fun forget(id: Long) = withContext(main) { store.forget(id) }
    override suspend fun empty() = withContext(main) { store.emptyTrash() }
}
