package com.gabriele.pallino.data.spaces.local

import com.gabriele.pallino.data.DataEditor
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.local.DataDao
import com.gabriele.pallino.data.local.MetaEntity
import com.gabriele.pallino.data.local.RoomStore
import com.gabriele.pallino.data.local.SpaceSyncEntity
import com.gabriele.pallino.data.spaces.LocalDeletion
import com.gabriele.pallino.data.spaces.LocalSpace
import com.gabriele.pallino.data.spaces.LocalSpaces
import com.gabriele.pallino.data.spaces.RemoteSpaces
import com.gabriele.pallino.data.spaces.SpaceSyncStep
import com.gabriele.pallino.data.spaces.mergePlan
import kotlinx.coroutines.flow.Flow
import java.time.Clock
import java.time.Instant

/**
 * The spaces here as the sync sees them, in the Room database: the spaces themselves (what the app's rules keep) and
 * space_sync, this phone's view of them on its account. Each operation is one transaction.
 */
internal class RoomSpaceSyncStore(private val data: RoomStore, private val clock: Clock = Clock.systemUTC()) {
    fun observePending(): Flow<Boolean> = data.observeSpacesToSync()

    /**
     * The spaces here are in step with [account] ("server|email") from now on. Another account (or none before): what
     * was known of the last one is forgotten, so every space here is new to this one; the spaces themselves stay.
     */
    suspend fun forAccount(account: String) = data.editWithSync { _, dao ->
        if (dao.meta(ACCOUNT) != account) {
            dao.clearProjectSync()
            dao.deleteMeta("sync_revision")
            dao.deleteMeta("sync_initialized")
            dao.deleteSpaceTombstones()
            dao.forgetRemoteSpaces()
            dao.upsertMeta(MetaEntity(ACCOUNT, account))
        }
    }

    /** Nothing known of any account: every space here is new to the next one, and no deletion is left to tell. */
    suspend fun forget() = data.editWithSync { _, dao ->
        dao.clearSpaceSync()
        dao.clearProjectSync()
        dao.deleteMeta("sync_revision")
        dao.deleteMeta("sync_initialized")
        dao.deleteMeta(ACCOUNT)
    }

    suspend fun read(): LocalSpaces = data.editWithSync { editor, dao -> localOf(editor, dao) }

    /** Gives the spaces in [ids] their id on the account, before they are sent (so that a retry sends the same). */
    suspend fun assign(ids: Map<SpaceId, String>) = data.editWithSync { _, dao ->
        val rows = dao.spaceSync().associateBy { it.spaceId }
        dao.upsertSpaceSync(
            ids.mapNotNull { (id, remote) ->
                val row = rows[id.value] ?: SpaceSyncEntity(id.value, null, Instant.EPOCH.toString(), null, pending = true)
                row.takeIf { it.remoteId == null }?.copy(remoteId = remote)
            },
        )
    }

    /** What the account answered to [sent], applied to the spaces as they are now (they may have changed since). */
    suspend fun apply(sent: LocalSpaces, remote: RemoteSpaces) = data.editWithSync { editor, dao ->
        applyTo(editor, dao, sent, remote)
    }

    fun applyTo(editor: DataEditor, dao: DataDao, sent: LocalSpaces, remote: RemoteSpaces, remove: Boolean = true) {
        val now = localOf(editor, dao)
        val steps = mergePlan(now, sent, remote) { id -> editor.spaceOf(id) == null && now.deleted.none { it.id == id } }.filter { remove || it !is SpaceSyncStep.Remove }
        // the app's rules first: what they change, the save marks as changed here; then the marks are set right
        val kept = mutableSetOf<SpaceId>()
        steps.forEach { step ->
            when (step) {
                is SpaceSyncStep.Take -> editor.takeSpace(step.id, step.remote.name, step.remote.palette, step.remote.prompt)
                // the last space can't go: it stays, and goes back to the account
                is SpaceSyncStep.Remove -> if (!editor.deleteSpace(step.id, null)) kept += step.id
                else -> Unit
            }
        }
        val rows = dao.spaceSync().associateBy { it.spaceId }
        val forgotten = mutableListOf<String>()
        val written = steps.mapNotNull { step ->
            when (step) {
                is SpaceSyncStep.Forget -> {
                    val row = rows[step.id.value]
                    if (row?.deletedAt != null) { forgotten += step.id.value; null } else row?.copy(remoteId = null, pending = true)
                }
                is SpaceSyncStep.Take -> SpaceSyncEntity(step.id.value, step.remote.id, step.remote.updatedAt.toString(), null, pending = false)
                is SpaceSyncStep.Settle -> rows[step.id.value]?.copy(updatedAt = step.updatedAt.toString(), pending = false)
                is SpaceSyncStep.Remove -> if (step.id in kept) {
                    rows[step.id.value]?.copy(updatedAt = clock.instant().toString(), deletedAt = null, pending = true)
                } else {
                    SpaceSyncEntity(step.id.value, step.remoteId, rows[step.id.value]?.updatedAt ?: Instant.EPOCH.toString(),
                        step.deletedAt.toString(), pending = false)
                }
                is SpaceSyncStep.Acknowledge -> rows[step.id.value]?.copy(pending = false)
            }
        }
        // ids on the account are unique here: the ones let go first
        dao.deleteSpaceSync(forgotten)
        dao.upsertSpaceSync(written.filter { it.remoteId == null })
        dao.upsertSpaceSync(written.filter { it.remoteId != null })
    }

    private fun localOf(editor: DataEditor, dao: DataDao): LocalSpaces {
        val rows = dao.spaceSync().associateBy { it.spaceId }
        val spaces = editor.spaces.map { s ->
            val row = rows[s.id.value]
            // a space from before the sync: when it last changed isn't known, so the account's change wins
            LocalSpace(s.id, s.name, s.palette, s.prompt, row?.remoteId, row?.updatedAt?.let(Instant::parse) ?: Instant.EPOCH)
        }
        val live = editor.spaces.map { it.id.value }.toSet()
        val deleted = rows.values.filter { it.deletedAt != null && it.remoteId != null && it.spaceId !in live }
            .map { LocalDeletion(SpaceId(it.spaceId), it.remoteId!!, Instant.parse(it.deletedAt!!), it.pending) }
        return LocalSpaces(dao.meta(ACCOUNT), spaces, deleted)
    }

    private companion object {
        /** The account the ids in space_sync are of. */
        const val ACCOUNT = "cloud_account"
    }
}
