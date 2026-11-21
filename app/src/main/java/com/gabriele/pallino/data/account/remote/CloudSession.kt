package com.gabriele.pallino.data.account.remote

import com.gabriele.pallino.data.account.CloudAccount
import com.gabriele.pallino.data.account.CloudError
import com.gabriele.pallino.data.account.CloudResult
import kotlinx.coroutines.flow.StateFlow

/**
 * The Pallino Cloud session on this phone as every remote source sees it (the sync, the events, the push
 * registration): who is signed in, and calls made as them. Whoever keeps the tokens ([VaultCloudSession]) is behind
 * it; nothing else reads or renews one.
 */
interface CloudSession {
    /** Who this phone is signed in as, now and after every change. */
    val account: StateFlow<CloudAccount>

    /**
     * [call] with a valid access token for the session's server: renewed first when it is about to end, and once more
     * if the server says it has (then [call] runs again, once). [CloudError.SessionEnded] when there is no session or
     * the server ended it.
     */
    suspend fun <T> authorized(call: suspend (server: String, token: String) -> CloudResult<T>): CloudResult<T>
}
