package com.gabriele.pallino.data.spaces.remote

import com.gabriele.pallino.data.account.CloudResult
import com.gabriele.pallino.data.remote.CloudHttp
import com.gabriele.pallino.data.remote.CloudJson
import com.gabriele.pallino.data.spaces.LocalDeletion
import com.gabriele.pallino.data.spaces.LocalSpace
import com.gabriele.pallino.data.spaces.RemoteSpace
import com.gabriele.pallino.data.spaces.RemoteSpaces

/** The space routes of Pallino Cloud's API v1 that the sync uses. */
internal class SpacesApi(private val http: CloudHttp) {
    /** The account's spaces. */
    suspend fun list(server: String, token: String): CloudResult<List<RemoteSpace>> =
        http.call(server, "GET", "/v1/spaces", token) { body -> CloudJson.decodeFromString<List<SpaceDto>>(body).map { it.toRemote() } }

    /**
     * Sends [spaces] (those with an id on the account) and the [deleted] the account hasn't heard of; the answer is
     * the account's state, each space decided by its latest change.
     */
    suspend fun sync(server: String, token: String, spaces: List<LocalSpace>, deleted: List<LocalDeletion>): CloudResult<RemoteSpaces> {
        val request = SyncRequestDto(
            spaces.mapNotNull { s -> s.remoteId?.let { SyncSpaceDto(it, nameFor(s.name), s.palette.coerceIn(0, 7), promptFor(s.prompt), s.updatedAt.toString()) } },
            deleted.map { TombstoneDto(it.remoteId, it.deletedAt.toString()) },
        )
        return http.call(server, "POST", "/v1/spaces/sync", token, CloudJson.encodeToString(request)) { body ->
            CloudJson.decodeFromString<SyncResponseDto>(body).toRemote()
        }
    }

    private companion object {
        /** What the account takes: 1–100 characters on one line. */
        fun nameFor(name: String): String =
            name.replace(Regex("[\\r\\n\\u0000]+"), " ").trim().ifEmpty { "Space" }.let { firstCodePoints(it, 100).trimEnd() }

        /** At most 10,000 characters. */
        fun promptFor(prompt: String): String = firstCodePoints(prompt.replace("\u0000", ""), 10_000)

        fun firstCodePoints(s: String, n: Int): String =
            if (s.codePointCount(0, s.length) <= n) s else s.substring(0, s.offsetByCodePoints(0, n))
    }
}
