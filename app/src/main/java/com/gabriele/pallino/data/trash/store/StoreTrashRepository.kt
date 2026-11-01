package com.gabriele.pallino.data.trash.store

import com.gabriele.pallino.data.AppStore
import com.gabriele.pallino.data.trash.TrashRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** [TrashRepository] on the [AppStore]. */
class StoreTrashRepository(
    private val store: AppStore,
    private val main: CoroutineDispatcher = Dispatchers.Main.immediate,
) : TrashRepository {
    override suspend fun restore(id: Long) = withContext(main) { store.restore(id) }
}
