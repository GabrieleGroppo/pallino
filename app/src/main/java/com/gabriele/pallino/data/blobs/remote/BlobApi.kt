package com.gabriele.pallino.data.blobs.remote

import com.gabriele.pallino.data.account.CloudResult

/**
 * The pictures of a space on Pallino Cloud (PUT and GET /v1/spaces/{space}/blobs/{sha256}); [HttpBlobApi] travels. A
 * refusal about the picture itself is an answer, not a failure: [BlobUpload.Refused].
 */
internal interface BlobApi {
    /** Uploads [bytes] (of type [mime]) as the picture [sha256] of [space]. */
    suspend fun put(server: String, token: String, space: String, sha256: String, mime: String, bytes: ByteArray): CloudResult<BlobUpload>

    /** The picture [sha256] of [space]; null when the space hasn't it (or this account isn't in it). */
    suspend fun get(server: String, token: String, space: String, sha256: String): CloudResult<ByteArray?>
}

/** What became of an upload. */
internal sealed interface BlobUpload {
    /** The space has it (now, or already). */
    data object Stored : BlobUpload

    /** The account won't take it as it is: [code] is the error's (`blob_too_large`, `quota_exceeded`, `unsupported_media_type`, `hash_mismatch`, `not_found`). */
    data class Refused(val code: String) : BlobUpload
}
