package com.gabriele.pallino.logic.sync

import com.gabriele.pallino.data.account.AccountRepository
import com.gabriele.pallino.data.account.CloudAccount
import com.gabriele.pallino.data.push.PushRegistrar
import com.gabriele.pallino.data.spaces.SpaceEvent
import com.gabriele.pallino.data.spaces.SyncSpacesResult
import com.gabriele.pallino.data.sync.ContentSyncRepository
import com.gabriele.pallino.data.sync.SyncScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.Duration

/**
 * When this phone and its Pallino Cloud account are brought in step. The phone's own data is what the app works on:
 * nothing here makes a screen wait.
 * - A change here goes a moment later ([DEBOUNCE_MS], so that typing a name sends it once), and is queued with the
 *   [scheduler] at once, so that it goes even if the app is closed first.
 * - Signing in syncs.
 * - Every [PERIOD] while signed in, the app open or not, the account is asked whether it has anything new ([once]):
 *   the one way a change made elsewhere arrives that needs neither the app on screen nor a push.
 * - The app coming to the front asks the same ([now]); while it is on screen it listens ([listen]), and a push, where
 *   there is one, asks through the scheduler.
 * Asking costs one small request and writes nothing; only when the account has something new is anything downloaded.
 * A sync that fails is tried again by the scheduler when the network is back.
 */
class KeepInSync(
    private val account: AccountRepository,
    private val sync: ContentSyncRepository,
    private val scope: CoroutineScope,
    private val scheduler: SyncScheduler? = null,
    private val push: PushRegistrar? = null,
    private val network: Flow<Unit>? = null,
) {
    /** Starts following the account and the changes here; once, from the app. */
    @OptIn(FlowPreview::class)
    fun start() {
        scope.launch {
            account.observeAccount().map { it as? CloudAccount.SignedIn }.distinctUntilChanged().collect { who ->
                if (who == null) scheduler?.cancel() else {
                    // with a push too: one that doesn't arrive (the phone asleep, a token gone) is then made up for
                    scheduler?.periodic(PERIOD)
                    push?.register()
                }
            }
        }
        scope.launch {
            combine(account.observeAccount(), sync.observePending()) { a, pending -> a is CloudAccount.SignedIn && pending }
                .collect { if (it) scheduler?.enqueue() }
        }
        scope.launch {
            // signing in; the app starting signed in asks when it comes to the front (now)
            account.observeAccount().map { it is CloudAccount.SignedIn }.distinctUntilChanged().drop(1).filter { it }.collect { runSync() }
        }
        scope.launch {
            combine(account.observeAccount(), sync.observePending()) { a, pending -> a is CloudAccount.SignedIn && pending }
                .debounce(DEBOUNCE_MS).filter { it }.collect { runSync() }
        }
    }

    /** The app came back: another phone may have changed something. A sync if one is due, without waiting for it. */
    fun now() {
        scope.launch { once() }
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
                        is SpaceEvent.RevisionChanged -> if (event.revision > sync.revision() && runSync() is SyncSpacesResult.Synced) wait = FIRST_WAIT_MS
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

    /** The app went off screen: no listening (the periodic check and the next opening bring what changes meanwhile). */
    fun stopListening() {
        listening?.cancel()
        listening = null
        watchingNetwork?.cancel()
        watchingNetwork = null
    }

    /**
     * A sync, waiting for it: what the periodic check, a push and the app coming back ask for. With nothing to send
     * the sync first asks only where the account is ([ContentSyncRepository.sync]): when it has nothing new that is
     * all that happens, one request and nothing written here.
     */
    suspend fun once(): SyncSpacesResult = runSync()

    /**
     * Whether something here still waits to go after a sync: a note's text written moments ago rests a little before
     * it goes, so that the account doesn't get every pause; the scheduler tries again later.
     */
    suspend fun waiting(): Boolean = sync.observePending().first()

    private suspend fun runSync(): SyncSpacesResult {
        val result = sync.sync()
        if (result is SyncSpacesResult.Failed) scheduler?.enqueue()
        // the token may be new since the last time; the periodic check stays either way
        if (result is SyncSpacesResult.Synced) push?.register()
        return result
    }

    companion object {
        const val DEBOUNCE_MS = 2_000L
        const val FIRST_WAIT_MS = 2_000L
        const val MAX_WAIT_MS = 60_000L

        /** How often the account is asked for news with nothing else to prompt it. */
        val PERIOD: Duration = Duration.ofMinutes(30)
    }
}
