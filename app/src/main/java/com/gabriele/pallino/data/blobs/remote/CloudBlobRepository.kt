package com.gabriele.pallino.data.blobs.remote

import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.account.CloudAccount
import com.gabriele.pallino.data.account.CloudError
import com.gabriele.pallino.data.account.CloudResult
import com.gabriele.pallino.data.account.remote.CloudSession
import com.gabriele.pallino.data.attachments.AttachmentRepository
import com.gabriele.pallino.data.attachments.Picture
import com.gabriele.pallino.data.blobs.BlobItem
import com.gabriele.pallino.data.blobs.BlobRepository
import com.gabriele.pallino.data.blobs.BlobScheduler
import com.gabriele.pallino.data.blobs.BlobStore
import com.gabriele.pallino.data.blobs.BlobTransfer
import com.gabriele.pallino.data.blobs.BlobWaiting
import com.gabriele.pallino.data.sync.CapabilitiesRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * [BlobRepository] between the pictures here ([attachments], the app's files) and the spaces on the Pallino Cloud
 * account ([api]), as whoever [session] says is signed in, with what is known of each in [store]. Only with a server
 * whose [capabilities] keep pictures; [scheduler] runs [transfer] in the background. One transfer at a time.
 */
internal class CloudBlobRepository(
    private val session: CloudSession,
    private val api: BlobApi,
    private val store: BlobStore,
    private val attachments: AttachmentRepository,
    private val capabilities: CapabilitiesRepository,
    private val scheduler: BlobScheduler? = null,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : BlobRepository {
    private val lock = Mutex()

    override fun observeAvailable(): Flow<Boolean> =
        combine(session.account, capabilities.observeCapabilities()) { a, c -> a is CloudAccount.SignedIn && c?.blobs == true }.distinctUntilChanged()

    /** The file of picture [file] here, under its own name or another extension of the same picture (an import's ".jpeg"). */
    private fun located(file: String): File? {
        attachments.location(file).takeIf { it.isFile }?.let { return it }
        val hash = file.substringBefore('.')
        return EXTENSIONS.asSequence().map { attachments.location("$hash.$it") }.firstOrNull { it.isFile }
    }

    override fun observePictures(files: List<String>): Flow<Map<String, Picture>> {
        if (files.isEmpty()) return flowOf(emptyMap())
        return store.observeKnown(files.map { it.substringBefore('.') }.distinct()).map { known ->
            files.associateWith { f ->
                val size = known[f.substringBefore('.')]
                Picture(f, size?.width ?: 0, size?.height ?: 0, here = located(f) != null)
            }
        }.flowOn(io).distinctUntilChanged()
    }

    override suspend fun request(space: SpaceId, files: Collection<String>) {
        val wanted = withContext(io) { store.want(space, files) { located(it) != null } }
        if (wanted) scheduler?.enqueue()
    }

    override fun observePrefetch(): Flow<Boolean> = store.observePrefetch()

    override suspend fun setPrefetch(on: Boolean) {
        store.setPrefetch(on)
        if (on) scheduler?.prefetch()
    }

    override fun observeWaiting(): Flow<BlobWaiting> =
        combine(observeAvailable(), store.observeToTransfer(), store.observeAway(), store.observePrefetch()) { available, transfers, away, prefetch ->
            if (!available) BlobWaiting() else BlobWaiting(transfers, prefetch && away)
        }.distinctUntilChanged()

    override suspend fun transfer(everything: Boolean): BlobTransfer = lock.withLock {
        if (session.account.value !is CloudAccount.SignedIn) return@withLock BlobTransfer.Done
        val abilities = when (val c = capabilities.capabilities()) {
            is CloudResult.Ok -> c.value
            is CloudResult.Failed -> return@withLock BlobTransfer.Retry
        }
        if (!abilities.blobs) return@withLock BlobTransfer.Done
        // first what goes: a note that shows a picture is better with it there before anyone opens it
        for (item in store.uploads()) {
            val file = located(item.file)
            if (file == null) {
                // a picture this phone never had the file of (a note from before): the account's to give
                store.away(item)
                continue
            }
            val bytes = withContext(io) { file.length() }
            val mime = MIME[file.extension.lowercase()]
            if (mime == null || bytes > abilities.limits.blobBytes) {
                store.refused(item, if (mime == null) "unsupported_media_type" else "blob_too_large")
                continue
            }
            val content = withContext(io) { file.readBytes() }
            when (val r = session.authorized { server, token -> api.put(server, token, item.remoteSpace, item.hash, mime, content) }) {
                is CloudResult.Ok -> when (val u = r.value) {
                    BlobUpload.Stored -> store.held(item)
                    is BlobUpload.Refused -> store.refused(item, u.code)
                }
                is CloudResult.Failed -> return@withLock failed(r.error)
            }
        }
        var notThere = false
        for (item in store.downloads(everything)) {
            if (located(item.file) != null) { store.held(item); continue }
            when (val r = session.authorized { server, token -> api.get(server, token, item.remoteSpace, item.hash) }) {
                is CloudResult.Ok -> {
                    val bytes = r.value
                    when {
                        // not on the account yet (the phone that has it hasn't uploaded it): asked again later
                        bytes == null -> { store.away(item, NOT_FOUND); notThere = true }
                        attachments.addFile(item.file, bytes) -> store.held(item)
                        // not what its name says: as good as missing
                        else -> { store.away(item, UNREADABLE); notThere = true }
                    }
                }
                is CloudResult.Failed -> return@withLock failed(r.error)
            }
        }
        if (notThere) BlobTransfer.Retry else BlobTransfer.Done
    }

    /** A failure of the network or the server: again later; a session that ended has nothing more to do. */
    private fun failed(error: CloudError) = if (error == CloudError.SessionEnded) BlobTransfer.Done else BlobTransfer.Retry

    private companion object {
        const val NOT_FOUND = "not_found"
        const val UNREADABLE = "hash_mismatch"
        /** The extensions of the pictures pallino-cloud takes, and their types. */
        val MIME = mapOf("webp" to "image/webp", "png" to "image/png", "jpg" to "image/jpeg", "jpeg" to "image/jpeg", "gif" to "image/gif")
        val EXTENSIONS = MIME.keys.toList()
    }
}
