package com.gabriele.pallino.data.transfer

import com.gabriele.pallino.data.Backup
import com.gabriele.pallino.data.ImportedNote
import com.gabriele.pallino.data.SpaceId

/** How many tasks and notes an import added. */
data class ImportResult(val tasks: Int, val notes: Int)

/** Everything in and out at once: backups, notes from files, erasing. */
interface TransferRepository {
    /** A full backup of everything (the .json of Export backup). */
    suspend fun exportBackup(): String

    /**
     * Adds a backup to what is here: spaces and projects join the ones with the same name, what is here already isn't
     * added twice, and the preferences stay (unless there is no user yet).
     */
    suspend fun importBackup(contents: Backup.Contents): ImportResult

    /** Replaces everything with a backup (an automatic one): back to that day. */
    suspend fun restoreBackup(contents: Backup.Contents)

    /** Adds notes read from files to [space]; the tasks they list are linked or made. Returns how many. */
    suspend fun importNotes(notes: List<ImportedNote>, space: SpaceId): Int

    /** Deletes every task, note, space, project, place and preference on this phone. */
    suspend fun eraseAll()
}
