package com.gabriele.pallino.data.spaces.remote

import com.gabriele.pallino.data.account.CloudResult
import com.gabriele.pallino.data.spaces.LocalDeletion
import com.gabriele.pallino.data.spaces.LocalSpace
import com.gabriele.pallino.data.spaces.RemoteSpace
import com.gabriele.pallino.data.spaces.RemoteSpaces

/** The space routes of Pallino Cloud's API v1 that the sync uses; [HttpSpacesApi] is the one that travels. */
internal interface SpacesApi {
    /** The account's spaces. */
    suspend fun list(server: String, token: String): CloudResult<List<RemoteSpace>>

    /**
     * Sends [spaces] (those with an id on the account) and the [deleted] the account hasn't heard of; the answer is
     * the account's state, each space decided by its latest change.
     */
    suspend fun sync(server: String, token: String, spaces: List<LocalSpace>, deleted: List<LocalDeletion>): CloudResult<RemoteSpaces>
}
