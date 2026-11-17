package com.gabriele.pallino.logic.sync

import com.gabriele.pallino.data.FakeAccountRepository
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.account.CloudAccount
import com.gabriele.pallino.data.account.CloudProfile
import com.gabriele.pallino.data.attachments.Picture
import com.gabriele.pallino.data.blobs.BlobRepository
import com.gabriele.pallino.data.blobs.BlobScheduler
import com.gabriele.pallino.data.blobs.BlobTransfer
import com.gabriele.pallino.data.blobs.BlobWaiting
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** When the pictures of the notes are given to the background, and when not. */
@OptIn(ExperimentalCoroutinesApi::class)
class KeepPicturesInStepTest {
    private class Blobs : BlobRepository {
        val waiting = MutableStateFlow(BlobWaiting())
        override fun observeAvailable() = flowOf(true)
        override fun observePictures(files: List<String>) = flowOf(emptyMap<String, Picture>())
        override suspend fun request(space: SpaceId, files: Collection<String>) = Unit
        override fun observePrefetch() = flowOf(false)
        override suspend fun setPrefetch(on: Boolean) = Unit
        override fun observeWaiting() = waiting
        override suspend fun transfer(everything: Boolean) = BlobTransfer.Done
    }

    private class Scheduler : BlobScheduler {
        var now = 0
        var inAdvance = 0
        var canceled = 0
        override fun enqueue() { now++ }
        override fun prefetch() { inAdvance++ }
        override fun cancel() { canceled++ }
    }

    private val ada = CloudAccount.SignedIn("https://example.test", CloudProfile("a@example.test", "A", "B", "id"))

    @Test fun whatWaitsGoesToTheBackgroundOnceAndSignedOutNothingDoes() = runTest {
        val account = FakeAccountRepository().apply { account.value = ada }
        val blobs = Blobs()
        val scheduler = Scheduler()
        KeepPicturesInStep(account, blobs, scheduler, backgroundScope).start()
        runCurrent()
        assertEquals(0, scheduler.now)
        blobs.waiting.value = BlobWaiting(transfers = true)
        runCurrent()
        assertEquals(1, scheduler.now)
        // the same again is nothing new
        blobs.waiting.value = BlobWaiting(transfers = true)
        runCurrent()
        assertEquals(1, scheduler.now)
        blobs.waiting.value = BlobWaiting(transfers = true, prefetch = true)
        runCurrent()
        assertEquals(1, scheduler.inAdvance)
        account.account.value = CloudAccount.SignedOut
        runCurrent()
        assertEquals(1, scheduler.canceled)
        val asked = scheduler.now
        blobs.waiting.value = BlobWaiting(transfers = false)
        runCurrent()
        blobs.waiting.value = BlobWaiting(transfers = true)
        runCurrent()
        assertEquals(asked, scheduler.now)
    }
}
