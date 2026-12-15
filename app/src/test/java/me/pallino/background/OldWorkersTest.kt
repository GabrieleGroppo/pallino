package me.pallino.background

import org.junit.Assert.assertEquals
import org.junit.Test

class OldWorkersTest {
    /** Every worker, under the name WorkManager kept for it before the package was me.pallino. */
    @Test fun itForgetsEveryWorkerByItsOldName() {
        val workers = listOf(SyncWorker::class, BlobWorker::class, AttachmentCleanupWorker::class)
        assertEquals(workers.map { it.java.name.replace("me.pallino.", "com.gabriele.pallino.") }, OldWorkers.tags)
    }
}
