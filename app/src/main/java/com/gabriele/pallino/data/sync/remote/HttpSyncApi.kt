package com.gabriele.pallino.data.sync.remote

import com.gabriele.pallino.data.account.CloudError
import com.gabriele.pallino.data.account.CloudResult
import com.gabriele.pallino.data.remote.CloudHttp
import com.gabriele.pallino.data.remote.CloudJson
import com.gabriele.pallino.data.sync.SyncDelta
import com.gabriele.pallino.data.sync.SyncRequest

/** [SyncApi] over HTTP, as JSON. */
internal class HttpSyncApi(private val http: CloudHttp) : SyncApi {
    override suspend fun sync(server: String, token: String, request: SyncRequest): CloudResult<SyncDelta> {
        // nothing to send: only where this phone has reached, which the account reads without merging anything
        val asks = request.projects.isEmpty() && request.deleted.isEmpty() && request.spaces.isEmpty() && request.deletedSpaces.isEmpty() &&
            request.notes.isEmpty() && request.deletedNotes.isEmpty() && request.tasks.isEmpty() && request.deletedTasks.isEmpty()
        val body = if (asks && request.page.isNullOrEmpty()) CloudJson.encodeToString(SyncProbeDto(request.since, request.epoch?.ifEmpty { null }))
            else CloudJson.encodeToString(ContentSyncRequestDto.of(request))
        return http.call(server, "POST", PATH, token, body, errorFor = ::errorFor) { CloudJson.decodeFromString<SyncDeltaDto>(it).toModel() }
    }

    override suspend fun head(server: String, token: String, since: Long, epoch: String?): CloudResult<Long> =
        http.call(server, "POST", PATH, token, CloudJson.encodeToString(SyncProbeDto(since, epoch?.ifEmpty { null })), errorFor = ::errorFor) {
            CloudJson.decodeFromString<SyncHeadDto>(it).revision
        }

    private companion object {
        const val PATH = "/v1/sync"

        /** A 409 `reset_required`: the cursor, or a base, belongs to another history of the account. */
        fun errorFor(status: Int, code: String?): CloudError? = if (status == 409 && code == "reset_required") CloudError.ResetRequired else null
    }
}
