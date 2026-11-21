package com.gabriele.pallino.data.sync.remote

import com.gabriele.pallino.data.account.CloudError
import com.gabriele.pallino.data.account.CloudResult
import com.gabriele.pallino.data.sync.SyncDelta
import com.gabriele.pallino.data.sync.SyncRequest

/** The content sync of Pallino Cloud's API v1 (POST /v1/sync), the one exchange of contents; [HttpSyncApi] travels. */
internal interface SyncApi {
    /**
     * Sends [request]; the answer is what changed on the account after [SyncRequest.since] and what became of each
     * write. [CloudError.ResetRequired] when the account's history isn't the request's: nothing was written.
     */
    suspend fun sync(server: String, token: String, request: SyncRequest): CloudResult<SyncDelta>

    /**
     * The account's head, the revision of its latest change, asked from [since] (of [epoch]) so that the answer carries
     * nothing when it is the same. Sends nothing of this phone's, and the account merges nothing.
     */
    suspend fun head(server: String, token: String, since: Long, epoch: String?): CloudResult<Long>
}
