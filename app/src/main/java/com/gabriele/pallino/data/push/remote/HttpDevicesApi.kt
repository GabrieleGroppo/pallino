package com.gabriele.pallino.data.push.remote

import com.gabriele.pallino.data.account.CloudResult
import com.gabriele.pallino.data.remote.CloudHttp
import com.gabriele.pallino.data.remote.CloudJson
import kotlinx.serialization.Serializable

/** [DevicesApi] over HTTP, as JSON. */
internal class HttpDevicesApi(private val http: CloudHttp) : DevicesApi {
    override suspend fun register(server: String, token: String, pushToken: String): CloudResult<Unit> =
        http.call(server, "PUT", "/v1/devices/me", token, CloudJson.encodeToString(RegistrationDto(pushToken))) { }

    @Serializable private data class RegistrationDto(val token: String)
}
