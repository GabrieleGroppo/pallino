package com.gabriele.pallino.data.sync.remote

import com.gabriele.pallino.data.account.CloudAccount
import com.gabriele.pallino.data.account.CloudError
import com.gabriele.pallino.data.account.CloudResult
import com.gabriele.pallino.data.account.remote.CloudSession
import com.gabriele.pallino.data.spaces.SpaceSyncStore
import com.gabriele.pallino.data.spaces.SyncSpacesResult
import com.gabriele.pallino.data.spaces.remote.SpaceEvents
import com.gabriele.pallino.data.spaces.remote.SpacesApi
import com.gabriele.pallino.data.spaces.remoteIdsFor
import com.gabriele.pallino.data.sync.ContentSyncRepository
import com.gabriele.pallino.data.sync.ContentSyncStore
import com.gabriele.pallino.data.sync.ProjectRemoval
import com.gabriele.pallino.data.sync.ProjectWrite
import com.gabriele.pallino.data.sync.SyncCheck
import com.gabriele.pallino.data.sync.SyncRequest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

/**
 * [ContentSyncRepository] between this phone and its Pallino Cloud account: what is here ([spaces], [store]) and what
 * the account has ([api], [spacesApi], [events]), each behind its interface, as whoever [session] says is signed in.
 * One sync or check at a time.
 */
internal class CloudContentSyncRepository(private val session: CloudSession, private val api: SyncApi,
    private val spacesApi: SpacesApi, private val spaces: SpaceSyncStore, private val store: ContentSyncStore,
    private val events: SpaceEvents) : ContentSyncRepository {
    private val lock = Mutex()
    override suspend fun revision() = store.cursor()
    override fun observePending() = combine(spaces.observePending(), store.pending()) { a, b -> a || b }
    override fun observeRefused() = store.refused()
    override fun observeEvents() = if (session.account.value is CloudAccount.SignedIn) events.events() else emptyFlow()
    override suspend fun forgetAccount() = lock.withLock { spaces.forget() }

    /** The account as the store names it: the server and the account's immutable id (its email for old sessions). */
    private fun keyOf(who: CloudAccount.SignedIn) = "${who.server}|${who.profile.id.ifEmpty { who.profile.email }}"

    override suspend fun check(): SyncCheck = lock.withLock {
        val who = session.account.value as? CloudAccount.SignedIn ?: return@withLock SyncCheck.NotSignedIn
        // never in step with this account, or something here waits to be sent: a sync is due without asking
        if (store.account() != keyOf(who) || !store.initialized() || observePending().first()) return@withLock SyncCheck.Due
        val reached = store.cursor()
        val epoch = store.epoch()
        when (val head = session.authorized { server, token -> api.head(server, token, reached, epoch) }) {
            is CloudResult.Ok -> if (head.value == reached) SyncCheck.UpToDate else SyncCheck.Due
            is CloudResult.Failed -> when (head.error) {
                // another history (the server was restored): everything goes again, from the start
                CloudError.ResetRequired -> SyncCheck.Due.also { store.reset() }
                // what the server refuses of the question, the sync itself has to hear
                is CloudError.Rejected -> SyncCheck.Due
                else -> SyncCheck.Failed(head.error)
            }
        }
    }

    override suspend fun sync(): SyncSpacesResult = lock.withLock {
        val who = session.account.value as? CloudAccount.SignedIn ?: return@withLock SyncSpacesResult.NotSignedIn
        val key = keyOf(who)
        spaces.forAccount(key)
        var local = spaces.read()
        if (local.spaces.any { it.remoteId == null }) {
            when (val result = session.authorized { server, token -> spacesApi.list(server, token) }) {
                is CloudResult.Failed -> return@withLock SyncSpacesResult.Failed(result.error)
                is CloudResult.Ok -> spaces.assign(remoteIdsFor(local, result.value) { UUID.randomUUID().toString() }, result.value)
            }
        }
        var initial = !store.initialized()
        // a round in pages (protocol 2) goes on from where the last answer left it, with the same since
        var page: String? = null
        var roundSince = -1L
        var reset = false
        // Yield after a bounded number of pages under continuously changing data; worker retries if needed.
        repeat(100) {
            if (session.account.value != who) return@withLock SyncSpacesResult.NotSignedIn
            val since = store.cursor()
            // the cursor went back (something waited for a parent): the round starts again from there
            if (since != roundSince) page = null
            local = spaces.read()
            val ids = local.spaces.associate { it.id to it.remoteId }
            val pending = if (initial) emptyList() else store.prepare().filter { it.local == null || ids[it.local.space] != null }.take(200)
            // Space removals wait until every local project movement has been sent.
            val deleted = if (initial || pending.size == 200) emptyList() else local.deleted.filter { it.pending }
            val request = SyncRequest(since, page, store.epoch(),
                projects = pending.mapNotNull { p -> p.local?.let { ProjectWrite(p.remoteId, ids[it.space]!!, it.name, p.updatedAt, p.baseRevision) } },
                deleted = pending.filter { it.deletedAt != null }.map { ProjectRemoval(it.remoteId, it.deletedAt!!, it.baseRevision) },
                spaces = local.spaces, deletedSpaces = deleted)
            when (val result = session.authorized { server, token -> api.sync(server, token, request) }) {
                // another history of the account (its server was restored): once, from the start, nothing here touched
                is CloudResult.Failed -> if (result.error == CloudError.ResetRequired && !reset) {
                    reset = true
                    store.reset()
                    initial = true
                    page = null
                } else return@withLock SyncSpacesResult.Failed(result.error)
                is CloudResult.Ok -> {
                    if (session.account.value != who) return@withLock SyncSpacesResult.NotSignedIn
                    if (!store.apply(key, local.copy(deleted = deleted), pending, result.value, initial)) return@withLock SyncSpacesResult.Failed(CloudError.Unreachable)
                    page = result.value.page
                    roundSince = since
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
