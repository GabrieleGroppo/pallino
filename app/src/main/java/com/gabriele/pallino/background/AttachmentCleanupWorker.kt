package com.gabriele.pallino.background

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.gabriele.pallino.PallinoApp
import com.gabriele.pallino.data.logProblem
import java.util.concurrent.TimeUnit

/** Once a day, forgets the pictures no note and no trash entry shows any more (AttachmentRepository.forgetUnused). */
class AttachmentCleanupWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val attachments = (applicationContext as PallinoApp).container.attachments ?: return Result.success()
        return runCatching { attachments.forgetUnused() }.fold({ Result.success() }, { logProblem("forgetting unused pictures", it); Result.retry() })
    }

    companion object {
        fun schedule(context: Context) {
            runCatching {
                WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                    "attachments-cleanup", ExistingPeriodicWorkPolicy.KEEP,
                    PeriodicWorkRequestBuilder<AttachmentCleanupWorker>(1, TimeUnit.DAYS).build(),
                )
            }.onFailure { logProblem("scheduling the cleanup of pictures", it) }
        }
    }
}
