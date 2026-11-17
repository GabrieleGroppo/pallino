package com.gabriele.pallino.data.push.remote

import android.content.Context
import com.gabriele.pallino.data.account.remote.CloudSession
import com.gabriele.pallino.data.push.PushRegistrar
import com.gabriele.pallino.data.sync.CapabilitiesRepository

/** No Firebase classes or SDK in the foss variant. */
internal class FcmPushRegistrar(context: Context, session: CloudSession, capabilities: CapabilitiesRepository, devices: DevicesApi) : PushRegistrar {
    override suspend fun register() = false
}
