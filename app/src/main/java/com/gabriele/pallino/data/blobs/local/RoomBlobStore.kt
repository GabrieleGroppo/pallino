package com.gabriele.pallino.data.blobs.local

import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.blobs.BlobItem
import com.gabriele.pallino.data.blobs.BlobSize
import com.gabriele.pallino.data.blobs.BlobStore
import com.gabriele.pallino.data.local.BlobSyncEntity
import com.gabriele.pallino.data.local.MetaEntity
import com.gabriele.pallino.data.local.RoomStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.time.Clock

/**
 * [BlobStore] in the Room database: blob_sync, next to the attachments the notes show, and the choice of downloading
 * in advance in meta. The sync writes blob_sync too (what came, what the account is missing), in its own transactions.
 */
internal class RoomBlobStore(private val data: RoomStore, private val clock: Clock = Clock.systemUTC()) : BlobStore {
    private fun now() = clock.instant().toString()

    override suspend fun uploads(): List<BlobItem> = data.syncRows { dao ->
        val rows = dao.blobsToUpload()
        val mimes = rows.map { it.hash }.distinct().chunked(500).flatMap { dao.attachments(it) }.associate { it.hash to it.mime }
        rows.map { BlobItem(SpaceId(it.spaceId), it.remoteSpace, it.hash + "." + extensionOf(mimes[it.hash])) }
    }

    override suspend fun downloads(everything: Boolean): List<BlobItem> = data.syncRows { dao ->
        val spaces = dao.spaceSync().filter { it.deletedAt == null && it.remoteId != null }.associate { it.spaceId to it.remoteId!! }
        dao.blobsToDownload(everything).mapNotNull { row -> spaces[row.spaceId]?.let { BlobItem(SpaceId(row.spaceId), it, row.file) } }
    }

    private suspend fun write(item: BlobItem, change: (BlobSyncEntity) -> BlobSyncEntity) = data.syncRows { dao ->
        val row = dao.blobSync(item.space.value, listOf(item.hash)).firstOrNull()
            ?: BlobSyncEntity(item.hash, item.space.value, item.file, BlobSyncEntity.REMOTE, updatedAt = now())
        dao.upsertBlobSync(listOf(change(row).copy(updatedAt = now())))
    }

    override suspend fun held(item: BlobItem) = write(item) { it.copy(state = BlobSyncEntity.HELD, wanted = false, error = null) }

    override suspend fun refused(item: BlobItem, why: String) = write(item) { it.copy(state = BlobSyncEntity.REFUSED, wanted = false, error = why) }

    override suspend fun away(item: BlobItem, why: String?) = write(item) { it.copy(state = BlobSyncEntity.REMOTE, error = why) }

    override suspend fun want(space: SpaceId, files: Collection<String>, here: (String) -> Boolean): Boolean {
        val missing = files.filterNot(here).associateBy { it.substringBefore('.') }
        if (missing.isEmpty()) return false
        return data.syncRows { dao ->
            val rows = dao.blobSync(space.value, missing.keys.toList()).associateBy { it.hash }
            val changed = missing.mapNotNull { (hash, file) ->
                val row = rows[hash]
                when {
                    row == null -> BlobSyncEntity(hash, space.value, file, BlobSyncEntity.REMOTE, wanted = true, updatedAt = now())
                    // the space can't have it: nothing to ask
                    row.state == BlobSyncEntity.REFUSED -> null
                    // asked again, also after a download that found nothing
                    row.state == BlobSyncEntity.REMOTE && row.wanted && row.error == null -> null
                    // held there (sent from here once, or come): its file is gone from here, and comes back
                    else -> row.copy(state = BlobSyncEntity.REMOTE, wanted = true, error = null, updatedAt = now())
                }
            }
            if (changed.isNotEmpty()) dao.upsertBlobSync(changed)
            changed.isNotEmpty() || rows.values.any { it.state == BlobSyncEntity.REMOTE && it.wanted }
        }
    }

    override fun observeKnown(hashes: List<String>): Flow<Map<String, BlobSize>> =
        combine(data.observeSyncRows { it.observeAttachments(hashes) }, data.observeSyncRows { it.observeBlobSync(hashes) }) { here, told ->
            told.filter { it.width > 0 && it.height > 0 }.associate { it.hash to BlobSize(it.width, it.height) } +
                here.associate { it.hash to BlobSize(it.width, it.height) }
        }.distinctUntilChanged()

    override fun observeToTransfer(): Flow<Boolean> = data.observeSyncRows { it.observeBlobsToTransfer() }.distinctUntilChanged()

    override fun observeAway(): Flow<Boolean> = data.observeSyncRows { it.observeBlobsAway() }.distinctUntilChanged()

    override fun observePrefetch(): Flow<Boolean> = data.observeMeta(PREFETCH).map { it == "1" }.distinctUntilChanged()

    override suspend fun setPrefetch(on: Boolean) = data.syncRows { dao ->
        if (on) dao.upsertMeta(MetaEntity(PREFETCH, "1")) else dao.deleteMeta(PREFETCH)
    }

    private companion object {
        /** In meta: "1" when the pictures come in advance, on a network that isn't metered. */
        const val PREFETCH = "pictures_in_advance"

        /** The extension a picture of [mime] has here (one of those pallino-cloud takes). */
        fun extensionOf(mime: String?) = when (mime) {
            "image/png" -> "png"
            "image/jpeg" -> "jpg"
            "image/gif" -> "gif"
            else -> "webp"
        }
    }
}
