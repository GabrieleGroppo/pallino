package me.pallino.data.push.remote

import android.content.Context
import me.pallino.data.account.remote.CloudSession
import me.pallino.data.push.PushRegistrar
import me.pallino.data.sync.CapabilitiesRepository

/** No Firebase classes or SDK in the foss variant. */
internal class FcmPushRegistrar(context: Context, session: CloudSession, capabilities: CapabilitiesRepository, devices: DevicesApi) : PushRegistrar {
    override suspend fun register() = false
}
