package com.gabriele.pallino.logic.sync

import com.gabriele.pallino.data.FakeAccountRepository
import com.gabriele.pallino.data.account.CloudAccount
import com.gabriele.pallino.data.account.CloudProfile
import com.gabriele.pallino.data.spaces.SpaceEvent
import com.gabriele.pallino.data.spaces.SyncSpacesResult
import com.gabriele.pallino.data.sync.ContentSyncRepository
import com.gabriele.pallino.data.sync.SyncScheduler
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class KeepInSyncTest {
    private class Sync : ContentSyncRepository {
        val pending = MutableStateFlow(false)
        val events = MutableSharedFlow<SpaceEvent>()
        var calls = 0
        var seen = 4L
        override suspend fun revision() = seen
        override fun observePending() = pending
        override fun observeEvents() = events
        override suspend fun forgetAccount() = Unit
        override suspend fun sync(): SyncSpacesResult { calls++; seen = 10; pending.value = false; return SyncSpacesResult.Synced }
    }
    private class Scheduler : SyncScheduler {
        var queued = 0
        var canceled = 0
        override fun enqueue() { queued++ }
        override fun periodic(enabled: Boolean) = Unit
        override fun cancel() { canceled++ }
    }
    private fun account() = FakeAccountRepository().apply {
        account.value = CloudAccount.SignedIn("https://example.test", CloudProfile("a@example.test", "A", "B", "id"))
    }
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
    @Test fun networkReturnSyncsAndTheListenerStopsWithTheActivity() = runTest {
        val sync = Sync()
        val network = MutableSharedFlow<Unit>()
        val keep = KeepInSync(account(), sync, backgroundScope, network = network)
        keep.listen(); runCurrent()
        network.emit(Unit); runCurrent()
        assertEquals(1, sync.calls)
        keep.stopListening(); runCurrent()
        assertEquals(0, network.subscriptionCount.value)
        assertEquals(0, sync.events.subscriptionCount.value)
    }
}
