package com.gabriele.pallino.data.transfer.store

import com.gabriele.pallino.data.AppStore
import com.gabriele.pallino.data.Backup
import com.gabriele.pallino.data.ImportedNote
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.transfer.ImportResult
import com.gabriele.pallino.data.transfer.TransferRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** [TransferRepository] on the [AppStore]. */
class StoreTransferRepository(
    private val store: AppStore,
    private val main: CoroutineDispatcher = Dispatchers.Main.immediate,
) : TransferRepository {
    override suspend fun exportBackup() = withContext(main) { Backup.write(store) }
    override suspend fun importBackup(contents: Backup.Contents) = withContext(main) {
        store.importBackup(contents).let { (tasks, notes) -> ImportResult(tasks, notes) }
    }
    override suspend fun restoreBackup(contents: Backup.Contents) = withContext(main) {
        store.replaceAll(contents.tasks, contents.notes, contents.settings, contents.spaces, contents.projects, contents.places)
    }
    override suspend fun importNotes(notes: List<ImportedNote>, space: SpaceId) = withContext(main) { store.importNotes(notes, space) }
    override suspend fun eraseAll() = withContext(main) { store.eraseAll() }
}
