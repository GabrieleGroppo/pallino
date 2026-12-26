package me.pallino.data.sync.remote

import me.pallino.data.account.CloudResult
import me.pallino.data.sync.ServerCapabilities

/** GET /v1/capabilities of Pallino Cloud's API v1, without a session; [HttpCapabilitiesApi] is the one that travels. */
internal fun interface CapabilitiesApi {
    suspend fun capabilities(server: String): CloudResult<ServerCapabilities>
}
