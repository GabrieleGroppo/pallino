package com.gabriele.pallino.data.blobs

import com.gabriele.pallino.data.SpaceId
import kotlinx.coroutines.flow.Flow

/**
 * What this phone keeps of the pictures on the account (blob_sync, next to the notes' attachments), as
 * [BlobRepository]'s implementation works on it; the database is behind it (data/blobs/local). Each operation is one
 * transaction.
 */
internal interface BlobStore {
    /** The pictures to upload, each with its space here and on the account: their file is here, the space's isn't known to have it. */
    suspend fun uploads(): List<BlobItem>

    /** The pictures to download: those asked, or with [everything] every one the account has and this phone hasn't. */
    suspend fun downloads(everything: Boolean): List<BlobItem>

    /** The space on the account has [item]: uploaded from here, or downloaded from there. */
    suspend fun held(item: BlobItem)

    /** The account won't take [item] ([why]: its error's code); not tried again. */
    suspend fun refused(item: BlobItem, why: String)

    /** [item] isn't here and is the account's to give (an upload whose file is gone), or its download found nothing ([why]). */
    suspend fun away(item: BlobItem, why: String? = null)

    /** Marks those of [files] (in a note of [space]) that aren't here as asked; true when one is to download. */
    suspend fun want(space: SpaceId, files: Collection<String>, here: (String) -> Boolean): Boolean

    /** What is known of [hashes] there, as (file, width, height) of the largest known; again after every change of them. */
    fun observeKnown(hashes: List<String>): Flow<Map<String, BlobSize>>

    /** Whether something waits to go, or was asked and is to come; again after every change. */
    fun observeToTransfer(): Flow<Boolean>

    /** Whether some picture the account has isn't here; again after every change. */
    fun observeAway(): Flow<Boolean>

    fun observePrefetch(): Flow<Boolean>

    suspend fun setPrefetch(on: Boolean)
}

/** A picture in a space: its [file] ("<hash>.webp"), the space here and its id on the account. */
internal data class BlobItem(val space: SpaceId, val remoteSpace: String, val file: String) {
    val hash: String get() = file.substringBefore('.')
}

/** What is known of a picture's size: from the picture here, or from what the account was told of it. */
internal data class BlobSize(val width: Int, val height: Int)
