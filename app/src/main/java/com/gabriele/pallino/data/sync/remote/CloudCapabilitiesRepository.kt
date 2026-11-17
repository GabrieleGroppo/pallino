package com.gabriele.pallino.data.sync.remote

import com.gabriele.pallino.data.account.CloudAccount
import com.gabriele.pallino.data.account.CloudError
import com.gabriele.pallino.data.account.CloudResult
import com.gabriele.pallino.data.account.remote.CloudSession
import com.gabriele.pallino.data.sync.CapabilitiesRepository
import com.gabriele.pallino.data.sync.ServerCapabilities
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * [CapabilitiesRepository] for the server [session] is signed in to: asked through [api] once per server while the
 * app runs (a server's abilities change with its version, not while the app is open), one question at a time.
 */
internal class CloudCapabilitiesRepository(private val session: CloudSession, private val api: CapabilitiesApi) : CapabilitiesRepository {
    private val lock = Mutex()
    private val known = MutableStateFlow<Map<String, ServerCapabilities>>(emptyMap())

    override suspend fun capabilities(): CloudResult<ServerCapabilities> = lock.withLock {
        val server = (session.account.value as? CloudAccount.SignedIn)?.server ?: return@withLock CloudResult.Failed(CloudError.SessionEnded)
        known.value[server]?.let { return@withLock CloudResult.Ok(it) }
        api.capabilities(server).also { if (it is CloudResult.Ok) known.value = known.value + (server to it.value) }
    }

    override fun observeCapabilities(): Flow<ServerCapabilities?> =
        combine(session.account, known) { account, known -> (account as? CloudAccount.SignedIn)?.let { known[it.server] } }
}
