package com.gabriele.pallino.logic.sync

import com.gabriele.pallino.data.FakeAccountRepository
import com.gabriele.pallino.data.account.CloudAccount
import com.gabriele.pallino.data.account.CloudError
import com.gabriele.pallino.data.account.CloudProfile
import com.gabriele.pallino.data.push.PushRegistrar
import com.gabriele.pallino.data.spaces.SpaceEvent
import com.gabriele.pallino.data.spaces.SyncSpacesResult
import com.gabriele.pallino.data.sync.ContentSyncRepository
import com.gabriele.pallino.data.sync.SyncCheck
import com.gabriele.pallino.data.sync.SyncScheduler
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import java.time.Duration

@OptIn(ExperimentalCoroutinesApi::class)
class KeepInSyncTest {
    private class Sync : ContentSyncRepository {
        val pending = MutableStateFlow(false)
        val events = MutableSharedFlow<SpaceEvent>()
        var calls = 0
        var checks = 0
        var seen = 4L
        /** What the account answers when asked; null: as the engine would, from where the account is ([head]). */
        var check: SyncCheck? = null
        var head = 4L
        override suspend fun revision() = seen
        override fun observeRefused() = kotlinx.coroutines.flow.flowOf(emptyList<com.gabriele.pallino.data.sync.RefusedProject>())
        override suspend fun check(): SyncCheck { checks++; return check ?: if (pending.value || head != seen) SyncCheck.Due else SyncCheck.UpToDate }
        override fun observePending() = pending
        override fun observeEvents() = events
        override suspend fun forgetAccount() = Unit
        override suspend fun sync(): SyncSpacesResult { calls++; seen = maxOf(10, head); pending.value = false; return SyncSpacesResult.Synced }
    }
    private class Scheduler : SyncScheduler {
        var queued = 0
        var canceled = 0
        val periods = mutableListOf<Duration>()
        /** Whether the periodic check is set, as WorkManager would have it. */
        var periodic = false
        override fun enqueue() { queued++ }
        override fun periodic(every: Duration) { periods += every; periodic = true }
        override fun cancel() { canceled++; periodic = false }
    }
    private val ada = CloudAccount.SignedIn("https://example.test", CloudProfile("a@example.test", "A", "B", "id"))
    private fun account() = FakeAccountRepository().apply { account.value = ada }

    @Test fun oldRevisionDoesNotFetchAndNewRevisionDoes() = runTest {
        val sync = Sync()
        val keep = KeepInSync(account(), sync, backgroundScope)
        keep.listen(); runCurrent()
        sync.events.emit(SpaceEvent.RevisionChanged(4)); runCurrent()
        assertEquals(0, sync.calls)
        sync.events.emit(SpaceEvent.RevisionChanged(5)); runCurrent()
        assertEquals(1, sync.calls)
        sync.events.emit(SpaceEvent.RevisionChanged(10)); runCurrent()
        assertEquals(1, sync.calls)
    }
    @Test fun localPendingQueuesDurablyBeforeTheForegroundDebounce() = runTest {
        val sync = Sync()
        val scheduler = Scheduler()
        KeepInSync(account(), sync, backgroundScope, scheduler).start(); runCurrent()
        sync.pending.value = true; runCurrent()
        assertEquals(1, scheduler.queued)
        assertEquals(0, sync.calls)
    }
    @Test fun networkReturnAsksAndTheListenerStopsWithTheActivity() = runTest {
        val sync = Sync().apply { head = 7 }
        val network = MutableSharedFlow<Unit>()
        val keep = KeepInSync(account(), sync, backgroundScope, network = network)
        keep.listen(); runCurrent()
        network.emit(Unit); runCurrent()
        assertEquals(1, sync.calls)
        keep.stopListening(); runCurrent()
        assertEquals(0, network.subscriptionCount.value)
        assertEquals(0, sync.events.subscriptionCount.value)
    }

    @Test fun signedInTheAccountIsCheckedEveryHalfHourWithAPushToo() = runTest {
        val scheduler = Scheduler()
        val account = account()
        var registrations = 0
        val push = PushRegistrar { registrations++; true }
        val keep = KeepInSync(account, Sync(), backgroundScope, scheduler, push)
        keep.start(); runCurrent()
        assertEquals(listOf(Duration.ofMinutes(30)), scheduler.periods)
        assertEquals(1, registrations)
        // a sync that registers the push again leaves the periodic check as it is
        account.account.value = CloudAccount.SignedOut; runCurrent()
        account.account.value = ada; runCurrent()
        assertTrue(registrations > 1)
        assertTrue(scheduler.periodic)
    }
    @Test fun signingOutStopsThePeriodicCheck() = runTest {
        val scheduler = Scheduler()
        val account = account()
        KeepInSync(account, Sync(), backgroundScope, scheduler).start(); runCurrent()
        assertTrue(scheduler.periodic)
        account.account.value = CloudAccount.SignedOut; runCurrent()
        assertFalse(scheduler.periodic)
        assertEquals(1, scheduler.canceled)
    }
    @Test fun signedOutNothingIsScheduled() = runTest {
        val scheduler = Scheduler()
        KeepInSync(FakeAccountRepository(), Sync(), backgroundScope, scheduler).start(); runCurrent()
        assertTrue(scheduler.periods.isEmpty())
    }

    @Test fun aCheckThatFindsNothingNewDownloadsNothing() = runTest {
        val sync = Sync()
        val keep = KeepInSync(account(), sync, backgroundScope, Scheduler())
        assertEquals(SyncSpacesResult.Synced, keep.once())
        assertEquals(listOf(1, 0), listOf(sync.checks, sync.calls))
        // the app coming back asks the same way
        keep.now(); runCurrent()
        assertEquals(listOf(2, 0), listOf(sync.checks, sync.calls))
    }
    @Test fun aCheckThatFindsNewsOnTheAccountSyncs() = runTest {
        val sync = Sync().apply { head = 12 }
        val keep = KeepInSync(account(), sync, backgroundScope, Scheduler())
        assertEquals(SyncSpacesResult.Synced, keep.once())
        assertEquals(1, sync.calls)
        assertEquals(12, sync.seen)
        assertEquals(SyncSpacesResult.Synced, keep.once())
        assertEquals(1, sync.calls)
    }
    @Test fun aCheckWithSomethingToSendSyncs() = runTest {
        val sync = Sync().apply { pending.value = true }
        assertEquals(SyncSpacesResult.Synced, KeepInSync(account(), sync, backgroundScope).once())
        assertEquals(1, sync.calls)
    }
    @Test fun aCheckThatCannotAskIsQueuedForWhenTheNetworkIsBack() = runTest {
        val sync = Sync().apply { check = SyncCheck.Failed(CloudError.Unreachable) }
        val scheduler = Scheduler()
        assertEquals(SyncSpacesResult.Failed(CloudError.Unreachable), KeepInSync(account(), sync, backgroundScope, scheduler).once())
        assertEquals(0, sync.calls)
        assertEquals(1, scheduler.queued)
    }
    @Test fun signedOutACheckDoesNothing() = runTest {
        val sync = Sync().apply { check = SyncCheck.NotSignedIn }
        val scheduler = Scheduler()
        assertEquals(SyncSpacesResult.NotSignedIn, KeepInSync(FakeAccountRepository(), sync, backgroundScope, scheduler).once())
        assertEquals(listOf(0, 0), listOf(sync.calls, scheduler.queued))
    }
}
