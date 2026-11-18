package com.gabriele.pallino.data.keys.remote

import com.gabriele.pallino.data.account.CloudResult
import com.gabriele.pallino.data.keys.KeyResult

/**
 * The API key routes of Pallino Cloud's API v1, with the session: listing, making, changing and revoking the account's
 * keys. [id] is a key's id. What the account refuses (a wrong password, too many keys) is an answer like any other
 * ([KeyResult.Refused]); [CloudResult.Failed] is for what keeps the question from being answered (no network, an
 * ended session), so that the session renews itself as for every call. [HttpApiKeysApi] is the one that travels.
 */
internal interface ApiKeysApi {
    suspend fun list(server: String, token: String): CloudResult<KeyResult<List<KeyDto>>>

    /** The key made, with its secret. */
    suspend fun create(server: String, token: String, request: CreateKeyDto): CloudResult<KeyResult<KeyDto>>

    suspend fun edit(server: String, token: String, id: String, request: EditKeyDto): CloudResult<KeyResult<KeyDto>>

    suspend fun revoke(server: String, token: String, id: String): CloudResult<KeyResult<Unit>>
}
