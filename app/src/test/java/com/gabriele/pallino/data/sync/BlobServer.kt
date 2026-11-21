package com.gabriele.pallino.data.sync

import com.gabriele.pallino.data.remote.ByteRequest
import com.gabriele.pallino.data.remote.ByteResponse
import com.gabriele.pallino.data.remote.ByteTransport
import java.io.IOException
import java.security.MessageDigest

/**
 * The picture routes of a pallino-cloud (PUT and GET /v1/spaces/{space}/blobs/{sha256}) for the engine's tests: each
 * space holds its own; the server checks the type, the size ([maxBytes]) and the hash. What a space holds is
 * [ContentServer.uploaded], which the notes' `missing_blobs` read. [down]: unreachable.
 */
class BlobServer(private val content: ContentServer, var maxBytes: Long = 10L shl 20) : ByteTransport {
    private val files = mutableMapOf<Pair<String, String>, ByteArray>()
    val puts = mutableListOf<String>()
    val gets = mutableListOf<String>()
    var down = false

    /** The space lost the picture (a cleanup, a restore): it is to upload again. */
    fun forget(space: String, hash: String) {
        files.remove(space to hash)
        content.uploaded[space]?.remove(hash)
    }

    fun holds(space: String, hash: String) = (space to hash) in files

    private fun error(status: Int, code: String) = ByteResponse(status, """{"error":{"code":"$code","message":"$code"}}""".toByteArray())

    override fun send(request: ByteRequest): ByteResponse {
        if (down) throw IOException("no network")
        if (!content.blobs) return error(503, "disabled")
        val (space, hash) = Regex("""/v1/spaces/([^/]+)/blobs/([^/]+)$""").find(request.url)?.destructured ?: return error(404, "not_found")
        if (space !in content.spaces) return error(404, "not_found")
        return when (request.method) {
            "PUT" -> {
                puts += hash
                val body = request.body ?: return error(411, "length_required")
                when {
                    request.headers["Content-Type"] !in setOf("image/webp", "image/png", "image/jpeg", "image/gif") -> error(415, "unsupported_media_type")
                    body.size > maxBytes -> error(413, "blob_too_large")
                    MessageDigest.getInstance("SHA-256").digest(body).joinToString("") { "%02x".format(it) } != hash -> error(400, "hash_mismatch")
                    else -> {
                        files[space to hash] = body
                        content.uploaded.getOrPut(space) { mutableSetOf() } += hash
                        ByteResponse(204, ByteArray(0))
                    }
                }
            }
            "GET" -> {
                gets += hash
                files[space to hash]?.let { ByteResponse(200, it, mapOf("etag" to "\"$hash\"")) } ?: error(404, "not_found")
            }
            else -> error(405, "method_not_allowed")
        }
    }
}
