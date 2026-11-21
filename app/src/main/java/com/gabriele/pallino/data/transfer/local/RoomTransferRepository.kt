package com.gabriele.pallino.data.transfer.local

import com.gabriele.pallino.data.DataEditor
import com.gabriele.pallino.data.local.DataDao
import com.gabriele.pallino.data.local.RoomStore
import com.gabriele.pallino.data.Backup
import com.gabriele.pallino.data.ImportedNote
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.spaces.local.SPACE_CONFLICTS
import com.gabriele.pallino.data.transfer.ImportResult
import com.gabriele.pallino.data.transfer.TransferRepository

/** [TransferRepository] on the [RoomStore]. */
class RoomTransferRepository(private val data: RoomStore) : TransferRepository {
    override suspend fun exportBackup() = data.edit { Backup.write(this) }
    override suspend fun importBackup(contents: Backup.Contents) = data.edit {
        importBackup(contents).let { (tasks, notes) -> ImportResult(tasks, notes) }
    }
    override suspend fun restoreBackup(contents: Backup.Contents) = data.editWithSync { editor, dao ->
        editor.replaceAll(contents.tasks, contents.notes, contents.settings, contents.spaces, contents.projects, contents.places)
        forgetTheAccount(dao)
    }
    override suspend fun importNotes(notes: List<ImportedNote>, space: SpaceId) = data.edit { importNotes(notes, space) }
    override suspend fun eraseAll() = data.editWithSync { editor, dao ->
        editor.eraseAll()
        forgetTheAccount(dao)
    }

    /**
     * Erasing and restoring are about this phone: the spaces they take away aren't deleted on the Pallino Cloud account
     * (nor, through it, on other phones). What the phone knew of the account is forgotten instead; the next sync brings
     * the account's spaces back, joining those here with the same id (and the empty ones by name), the account's fields winning.
     */
    private fun forgetTheAccount(dao: DataDao) {
        dao.clearSpaceSync()
        dao.clearProjectSync()
        dao.clearNoteSync()
        dao.clearTaskSync()
        dao.clearBlobSync()
        dao.deleteMeta("sync_pictures")
        dao.deleteMeta("sync_kinds")
        dao.deleteMeta("sync_revision")
        dao.deleteMeta("sync_initialized")
        dao.deleteMeta("sync_epoch")
        dao.deleteMeta("cloud_account")
        dao.deleteMeta(SPACE_CONFLICTS)
    }
}
