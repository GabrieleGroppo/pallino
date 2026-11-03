package com.gabriele.pallino.logic.sync

import com.gabriele.pallino.data.account.AccountRepository
import com.gabriele.pallino.data.account.CloudAccount
import com.gabriele.pallino.data.spaces.SpaceSyncRepository
import com.gabriele.pallino.data.spaces.SyncSpacesResult
import com.gabriele.pallino.data.spaces.SpaceEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * When the spaces go to Pallino Cloud and come back: on signing in, when the app comes to the front ([now]), and a
 * moment after a change here ([DEBOUNCE_MS], so that typing a name sends it once). A sync that
 * fails is tried again at the next of these.
 */
class KeepInSync(
    private val account: AccountRepository,
    private val sync: SpaceSyncRepository,
    private val scope: CoroutineScope,
    private val scheduler: com.gabriele.pallino.data.sync.SyncScheduler? = null,
    private val push: com.gabriele.pallino.data.push.PushRegistrar? = null,
    private val network: Flow<Unit>? = null,
) {
    /** Starts following the account and the changes here; once, from the app. */
    @OptIn(FlowPreview::class)
    fun start() {
        scope.launch {
            account.observeAccount().map { it as? CloudAccount.SignedIn }.distinctUntilChanged().collect { who ->
                if (who == null) scheduler?.cancel() else {
                    scheduler?.periodic(true)
                    if (push?.register() == true) scheduler?.periodic(false)
                }
            }
        }
        scope.launch {
            combine(account.observeAccount(), sync.observePending()) { a, pending -> a is CloudAccount.SignedIn && pending }
                .collect { if (it) scheduler?.enqueue() }
        }
        scope.launch {
            // signing in; the app starting signed in syncs when it comes to the front (now)
            account.observeAccount().map { it is CloudAccount.SignedIn }.distinctUntilChanged().drop(1).filter { it }.collect { runSync() }
        }
        scope.launch {
            combine(account.observeAccount(), sync.observePending()) { a, pending -> a is CloudAccount.SignedIn && pending }
                .debounce(DEBOUNCE_MS).filter { it }.collect { runSync() }
        }
    }

    /** A sync now (the app came back: another phone may have changed something). */
    fun now() {
        scope.launch { runSync() }
    }

    private var listening: Job? = null
    private var watchingNetwork: Job? = null

    /**
     * While the app is on screen: listens to the account and syncs when it says something changed, so that a change
     * on another phone shows here at once. When the listening ends (every quarter of an hour, with the token) it
     * starts again; when it is lost (no network) it waits, longer each time, up to [MAX_WAIT_MS]. Only signed in.
     */
    fun listen() {
        if (listening?.isActive == true) return
        if (watchingNetwork?.isActive != true) watchingNetwork = scope.launch { network?.collect { listening?.cancel(); listening = null; listen(); now() } }
        listening = scope.launch {
            var wait = FIRST_WAIT_MS
            while (isActive) {
                account.observeAccount().first { it is CloudAccount.SignedIn }
                var lost = false
                sync.observeEvents().conflate().collect { event ->
                    when (event) {
                        is SpaceEvent.RevisionChanged -> {
                            val reached = (sync as? com.gabriele.pallino.data.sync.ContentSyncRepository)?.revision() ?: -1
                            if (event.revision > reached && runSync() is SyncSpacesResult.Synced) wait = FIRST_WAIT_MS
                        }
                        SpaceEvent.Changed -> if (runSync() is SyncSpacesResult.Synced) wait = FIRST_WAIT_MS
                        is SpaceEvent.Lost -> lost = true
                    }
                }
                if (lost) {
                    delay(wait)
                    wait = (wait * 2).coerceAtMost(MAX_WAIT_MS)
                } else {
                    // the account closed it (a token ending): again at once, but never in a tight loop
                    delay(FIRST_WAIT_MS / 2)
                }
            }
        }
    }

    /** The app went off screen: no listening (the next sync is when it comes back). */
    fun stopListening() {
        listening?.cancel()
        listening = null
        watchingNetwork?.cancel()
        watchingNetwork = null
    }

    /** A sync, waiting for it. */
    suspend fun once(): SyncSpacesResult = runSync()

    private suspend fun runSync(): SyncSpacesResult {
        val result = sync.sync()
        if (result is SyncSpacesResult.Failed) scheduler?.enqueue()
        if (result is SyncSpacesResult.Synced && push?.register() == true) scheduler?.periodic(false)
        return result
    }

    companion object {
        const val DEBOUNCE_MS = 2_000L
        const val FIRST_WAIT_MS = 2_000L
        const val MAX_WAIT_MS = 60_000L
    }
}
