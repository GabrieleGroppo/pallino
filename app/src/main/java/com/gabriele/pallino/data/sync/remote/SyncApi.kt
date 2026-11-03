package com.gabriele.pallino.data.sync.remote

import com.gabriele.pallino.data.remote.CloudHttp
import com.gabriele.pallino.data.remote.CloudJson

internal class SyncApi(private val http: CloudHttp) {
    suspend fun sync(server: String, token: String, request: SyncRequest) =
        http.call(server, "POST", "/v1/sync", token, CloudJson.encodeToString(request)) { CloudJson.decodeFromString<SyncDelta>(it) }
}
