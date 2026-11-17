package com.gabriele.pallino.logic.spaces

import com.gabriele.pallino.data.FakeAccountRepository
import com.gabriele.pallino.data.account.CloudAccount
import com.gabriele.pallino.data.account.CloudError
import com.gabriele.pallino.data.account.CloudProfile
import com.gabriele.pallino.data.spaces.SpaceEvent
import com.gabriele.pallino.data.sync.ContentSyncRepository
import com.gabriele.pallino.data.sync.SyncCheck
import com.gabriele.pallino.data.spaces.SyncSpacesResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** When the spaces are synced, on virtual time. */
@OptIn(ExperimentalCoroutinesApi::class)
class KeepSpacesInSyncTest {
    private class FakeSync : ContentSyncRepository {
        val pending = MutableStateFlow(false)
        var syncs = 0
        override suspend fun revision() = 0L
        override fun observeRefused() = kotlinx.coroutines.flow.flowOf(emptyList<com.gabriele.pallino.data.sync.RefusedProject>())
        override suspend fun check() = SyncCheck.Due
        /** What each listening gets; by default the account says "changed" and then nothing until it is stopped. */
        var listening: () -> Flow<SpaceEvent> = { flow { emit(SpaceEvent.Changed); awaitCancellation() } }
        var opened = 0
        override fun observePending() = pending
        override suspend fun sync(): SyncSpacesResult { syncs++; pending.value = false; return SyncSpacesResult.Synced }
        override fun observeEvents(): Flow<SpaceEvent> { opened++; return listening() }
        override suspend fun forgetAccount() = Unit
    }

    private val ada = CloudAccount.SignedIn("http://10.0.2.2:8080", CloudProfile("ada@example.com", "Ada", "Lovelace"))

    private fun TestScope.started(account: FakeAccountRepository, sync: FakeSync) =
        KeepSpacesInSync(account, sync, backgroundScope).also { it.start(); runCurrent() }

    @Test fun signingInSyncsAndAStartAlreadySignedInWaitsForTheApp() = runTest {
        val account = FakeAccountRepository().apply { this.account.value = ada }
        val sync = FakeSync()
        val keep = started(account, sync)
        assertEquals(0, sync.syncs)
        keep.now()
        runCurrent()
        assertEquals(1, sync.syncs)
        account.account.value = CloudAccount.SignedOut
        runCurrent()
        account.account.value = ada
        runCurrent()
        assertEquals(2, sync.syncs)
    }

    @Test fun aChangeHereIsSentAMomentLaterOnce() = runTest {
        val account = FakeAccountRepository().apply { this.account.value = ada }
        val sync = FakeSync()
        started(account, sync)
        sync.pending.value = true
        advanceTimeBy(KeepSpacesInSync.DEBOUNCE_MS - 100)
        assertEquals(0, sync.syncs)
        advanceTimeBy(200)
        assertEquals(1, sync.syncs)
        advanceTimeBy(10_000)
        assertEquals(1, sync.syncs)
    }

    @Test fun signedOutChangesStayHere() = runTest {
        val account = FakeAccountRepository()
        val sync = FakeSync()
        started(account, sync)
        sync.pending.value = true
        advanceTimeBy(10_000)
        assertEquals(0, sync.syncs)
    }

    @Test fun listeningSyncsOnEveryChangeUntilTheAppGoes() = runTest {
        val account = FakeAccountRepository().apply { this.account.value = ada }
        val sync = FakeSync()
        val changes = MutableSharedFlow<SpaceEvent>()
        sync.listening = { changes }
        val keep = KeepSpacesInSync(account, sync, backgroundScope)
        keep.listen()
        keep.listen() // already listening: once
        runCurrent()
        assertEquals(1, sync.opened)
        changes.emit(SpaceEvent.Changed)
        runCurrent()
        changes.emit(SpaceEvent.Changed)
        runCurrent()
        assertEquals(2, sync.syncs)
        keep.stopListening()
        runCurrent()
        assertEquals(0, changes.subscriptionCount.value)
        advanceTimeBy(120_000)
        assertEquals(1, sync.opened)
    }

    @Test fun aLostListeningIsTriedAgainLaterEachTime() = runTest {
        val account = FakeAccountRepository().apply { this.account.value = ada }
        val sync = FakeSync()
        sync.listening = { flowOf(SpaceEvent.Lost(CloudError.Unreachable)) }
        KeepSpacesInSync(account, sync, backgroundScope).listen()
        runCurrent()
        assertEquals(1, sync.opened)
        advanceTimeBy(2_001)
        assertEquals(2, sync.opened)
        advanceTimeBy(4_000)
        assertEquals(3, sync.opened)
        advanceTimeBy(8_000)
        assertEquals(4, sync.opened)
        // never more than a minute apart
        advanceTimeBy(10 * 60_000)
        val opened = sync.opened
        advanceTimeBy(60_001)
        assertEquals(opened + 1, sync.opened)
    }

    @Test fun aListeningTheAccountClosesStartsAgain() = runTest {
        val account = FakeAccountRepository().apply { this.account.value = ada }
        val sync = FakeSync()
        sync.listening = { flowOf(SpaceEvent.Changed) }
        KeepSpacesInSync(account, sync, backgroundScope).listen()
        runCurrent()
        assertEquals(listOf(1, 1), listOf(sync.opened, sync.syncs))
        // again a moment later, not in a tight loop
        advanceTimeBy(KeepSpacesInSync.FIRST_WAIT_MS / 2 + 1)
        assertEquals(listOf(2, 2), listOf(sync.opened, sync.syncs))
    }

    @Test fun signedOutThereIsNoListening() = runTest {
        val account = FakeAccountRepository()
        val sync = FakeSync()
        KeepSpacesInSync(account, sync, backgroundScope).listen()
        advanceTimeBy(60_000)
        assertEquals(0, sync.opened)
        account.account.value = ada
        runCurrent()
        assertEquals(listOf(1, 1), listOf(sync.opened, sync.syncs))
    }
}
