package com.gabriele.pallino.logic.spaces

import com.gabriele.pallino.data.account.AccountRepository
import com.gabriele.pallino.data.account.CloudAccount
import com.gabriele.pallino.data.spaces.SpaceSyncRepository
import com.gabriele.pallino.data.spaces.SyncSpacesResult
import com.gabriele.pallino.data.spaces.SpaceEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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
class KeepSpacesInSync(
    private val account: AccountRepository,
    private val sync: SpaceSyncRepository,
    private val scope: CoroutineScope,
) {
    /** Starts following the account and the changes here; once, from the app. */
    @OptIn(FlowPreview::class)
    fun start() {
        scope.launch {
            // signing in; the app starting signed in syncs when it comes to the front (now)
            account.observeAccount().map { it is CloudAccount.SignedIn }.distinctUntilChanged().drop(1).filter { it }.collect { sync.sync() }
        }
        scope.launch {
            combine(account.observeAccount(), sync.observePending()) { a, pending -> a is CloudAccount.SignedIn && pending }
                .debounce(DEBOUNCE_MS).filter { it }.collect { sync.sync() }
        }
    }

    /** A sync now (the app came back: another phone may have changed something). */
    fun now() {
        scope.launch { sync.sync() }
    }

    private var listening: Job? = null

    /**
     * While the app is on screen: listens to the account and syncs when it says something changed, so that a change
     * on another phone shows here at once. When the listening ends (every quarter of an hour, with the token) it
     * starts again; when it is lost (no network) it waits, longer each time, up to [MAX_WAIT_MS]. Only signed in.
     */
    fun listen() {
        if (listening?.isActive == true) return
        listening = scope.launch {
            var wait = FIRST_WAIT_MS
            while (isActive) {
                account.observeAccount().first { it is CloudAccount.SignedIn }
                var lost = false
                sync.observeEvents().conflate().collect { event ->
                    when (event) {
                        SpaceEvent.Changed -> {
                            if (sync.sync() is SyncSpacesResult.Synced) wait = FIRST_WAIT_MS
                        }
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
    }

    /** A sync, waiting for it. */
    suspend fun once(): SyncSpacesResult = sync.sync()

    companion object {
        const val DEBOUNCE_MS = 2_000L
        const val FIRST_WAIT_MS = 2_000L
        const val MAX_WAIT_MS = 60_000L
    }
}
