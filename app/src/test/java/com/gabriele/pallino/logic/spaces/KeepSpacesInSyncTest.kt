package com.gabriele.pallino.logic.spaces

import com.gabriele.pallino.data.FakeAccountRepository
import com.gabriele.pallino.data.account.CloudAccount
import com.gabriele.pallino.data.account.CloudProfile
import com.gabriele.pallino.data.spaces.SpaceSyncRepository
import com.gabriele.pallino.data.spaces.SyncSpacesResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** When the spaces are synced, on virtual time. */
@OptIn(ExperimentalCoroutinesApi::class)
class KeepSpacesInSyncTest {
    private class FakeSync : SpaceSyncRepository {
        val pending = MutableStateFlow(false)
        var syncs = 0
        override fun observePending() = pending
        override suspend fun sync(): SyncSpacesResult { syncs++; pending.value = false; return SyncSpacesResult.Synced }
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
}
