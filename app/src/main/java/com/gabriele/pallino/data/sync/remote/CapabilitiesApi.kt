package com.gabriele.pallino.data.sync.remote

import com.gabriele.pallino.data.account.CloudResult
import com.gabriele.pallino.data.sync.ServerCapabilities

/** GET /v1/capabilities of Pallino Cloud's API v1, without a session; [HttpCapabilitiesApi] is the one that travels. */
internal fun interface CapabilitiesApi {
    suspend fun capabilities(server: String): CloudResult<ServerCapabilities>
}
