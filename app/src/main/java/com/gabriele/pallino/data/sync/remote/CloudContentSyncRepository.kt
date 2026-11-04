package com.gabriele.pallino.data.sync.remote

import com.gabriele.pallino.data.account.CloudAccount
import com.gabriele.pallino.data.account.CloudError
import com.gabriele.pallino.data.account.CloudResult
import com.gabriele.pallino.data.account.remote.CloudSession
import com.gabriele.pallino.data.spaces.SpaceEvent
import com.gabriele.pallino.data.spaces.SyncSpacesResult
import com.gabriele.pallino.data.spaces.local.RoomSpaceSyncStore
import com.gabriele.pallino.data.spaces.remote.SpaceEvents
import com.gabriele.pallino.data.spaces.remote.SpacesApi
import com.gabriele.pallino.data.spaces.remote.SyncSpaceDto
import com.gabriele.pallino.data.spaces.remote.TombstoneDto
import com.gabriele.pallino.data.spaces.remoteIdsFor
import com.gabriele.pallino.data.sync.ContentSyncRepository
import com.gabriele.pallino.data.sync.local.RoomContentSyncStore
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

internal class CloudContentSyncRepository(private val session: CloudSession, private val api: SyncApi,
    private val spacesApi: SpacesApi, private val spaces: RoomSpaceSyncStore, private val store: RoomContentSyncStore,
    private val events: SpaceEvents) : ContentSyncRepository {
    private val lock = Mutex()
    override suspend fun revision() = store.cursor()
    override fun observePending() = combine(spaces.observePending(), store.pending()) { a, b -> a || b }
    override fun observeEvents() = if (session.account.value is CloudAccount.SignedIn) events.events() else emptyFlow()
    override suspend fun forgetAccount() = lock.withLock { spaces.forget() }
    override suspend fun sync(): SyncSpacesResult = lock.withLock {
        val who = session.account.value as? CloudAccount.SignedIn ?: return@withLock SyncSpacesResult.NotSignedIn
        val key = "${who.server}|${who.profile.id.ifEmpty { who.profile.email }}"
        spaces.forAccount(key)
        var local = spaces.read()
        if (local.spaces.any { it.remoteId == null }) {
            when (val result = session.authorized { server, token -> spacesApi.list(server, token) }) {
                is CloudResult.Failed -> return@withLock SyncSpacesResult.Failed(result.error)
                is CloudResult.Ok -> spaces.assign(remoteIdsFor(local, result.value) { UUID.randomUUID().toString() }, result.value)
            }
        }
        var initial = !store.initialized()
        // Yield after a bounded number of pages under continuously changing data; worker retries if needed.
        repeat(100) {
            if (session.account.value != who) return@withLock SyncSpacesResult.NotSignedIn
            local = spaces.read()
            val ids = local.spaces.associate { it.id to it.remoteId }
            val pending = if (initial) emptyList() else store.prepare().filter { it.local == null || ids[it.local.space] != null }.take(200)
            // Space removals wait until every local project movement has been sent.
            val deleted = if (initial || pending.size == 200) emptyList() else local.deleted.filter { it.pending }
            val request = SyncRequest(store.cursor(),
                projects = pending.mapNotNull { p -> p.local?.let { ProjectInput(p.remoteId, ids[it.space]!!, it.name, p.updatedAt, p.baseRevision) } },
                deleted = pending.filter { it.deletedAt != null }.map { ProjectDeleteInput(it.remoteId, it.deletedAt!!, it.baseRevision) },
                spaces = local.spaces.map { SyncSpaceDto(it.remoteId!!, it.name, it.palette, it.prompt, it.updatedAt.toString()) },
                deletedSpaces = deleted.map { TombstoneDto(it.remoteId, it.deletedAt.toString()) })
            when (val result = session.authorized { server, token -> api.sync(server, token, request) }) {
                is CloudResult.Failed -> return@withLock SyncSpacesResult.Failed(result.error)
                is CloudResult.Ok -> {
                    if (session.account.value != who) return@withLock SyncSpacesResult.NotSignedIn
                    if (!store.apply(key, local.copy(deleted = deleted), pending, result.value, initial)) return@withLock SyncSpacesResult.Failed(CloudError.Unreachable)
                    if (!result.value.more) {
                        initial = false
                        if (store.prepare().isEmpty() && spaces.read().deleted.none { it.pending }) return@withLock SyncSpacesResult.Synced
                    }
                }
            }
        }
        SyncSpacesResult.Failed(CloudError.Unreachable)
    }
}
