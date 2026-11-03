package com.gabriele.pallino.data.spaces.remote

import com.gabriele.pallino.data.account.CloudAccount
import com.gabriele.pallino.data.account.CloudResult
import com.gabriele.pallino.data.account.remote.CloudSession
import com.gabriele.pallino.data.spaces.SpaceEvent
import com.gabriele.pallino.data.spaces.SpaceSyncRepository
import com.gabriele.pallino.data.spaces.SyncSpacesResult
import com.gabriele.pallino.data.spaces.local.RoomSpaceSyncStore
import com.gabriele.pallino.data.spaces.remoteIdsFor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

/**
 * [SpaceSyncRepository] on Pallino Cloud: the spaces here ([store]) sent to POST /v1/spaces/sync with the session's
 * token, and the account's answer applied here. Spaces the account doesn't know yet first get an id there, the one of
 * its space with the same name if there is one (GET /v1/spaces). [events] tells when another phone changed them.
 */
class CloudSpaceSyncRepository internal constructor(
    private val session: CloudSession,
    private val api: SpacesApi,
    private val store: RoomSpaceSyncStore,
    private val events: SpaceEvents? = null,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) : SpaceSyncRepository {
    private val lock = Mutex()

    override fun observePending(): Flow<Boolean> = store.observePending()

    override suspend fun forgetAccount() = lock.withLock { store.forget() }

    override fun observeEvents(): Flow<SpaceEvent> =
        if (events != null && session.account.value is CloudAccount.SignedIn) events.events() else emptyFlow()

    override suspend fun sync(): SyncSpacesResult = lock.withLock {
        val who = session.account.value as? CloudAccount.SignedIn ?: return@withLock SyncSpacesResult.NotSignedIn
        store.forAccount("${who.server}|${who.profile.email}")
        var local = store.read()
        if (local.spaces.any { it.remoteId == null }) {
            val remote = when (val r = session.authorized { server, token -> api.list(server, token) }) {
                is CloudResult.Ok -> r.value
                is CloudResult.Failed -> return@withLock SyncSpacesResult.Failed(r.error)
            }
            store.assign(remoteIdsFor(local, remote, newId))
            local = store.read()
        }
        val sent = local
        when (val r = session.authorized { server, token -> api.sync(server, token, sent.spaces, sent.deleted.filter { it.pending }) }) {
            is CloudResult.Ok -> {
                store.apply(sent, r.value)
                SyncSpacesResult.Synced
            }
            is CloudResult.Failed -> SyncSpacesResult.Failed(r.error)
        }
    }
}
