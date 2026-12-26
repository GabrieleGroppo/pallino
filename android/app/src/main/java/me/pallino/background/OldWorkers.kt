package me.pallino.background

import android.content.Context
import androidx.work.WorkManager
import me.pallino.data.logProblem

/**
 * Work queued before the package was me.pallino: WorkManager keeps the class name of its worker, which is gone, so it
 * would fail at every turn, and the daily cleanup ([AttachmentCleanupWorker], queued with KEEP) would never be queued
 * again. Each request carries its class name as a tag: this cancels them by it, before the app queues its work again
 * under the new names (WorkManager runs its operations in order).
 */
internal object OldWorkers {
    val tags = listOf("SyncWorker", "BlobWorker", "AttachmentCleanupWorker").map { "com.gabriele.pallino.background.$it" }

    fun forget(context: Context) {
        runCatching { WorkManager.getInstance(context).let { work -> tags.forEach(work::cancelAllWorkByTag) } }
            .onFailure { logProblem("forgetting the work of the old package", it) }
    }
}
