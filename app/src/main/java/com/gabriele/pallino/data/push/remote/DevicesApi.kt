package com.gabriele.pallino.data.push.remote

import com.gabriele.pallino.data.account.CloudResult

/** PUT /v1/devices/me of Pallino Cloud's API v1: where this session's pushes go; [HttpDevicesApi] is the one that travels. */
internal fun interface DevicesApi {
    suspend fun register(server: String, token: String, pushToken: String): CloudResult<Unit>
}
