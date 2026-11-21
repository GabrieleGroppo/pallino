package com.gabriele.pallino.background

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.gabriele.pallino.PallinoApp
import com.gabriele.pallino.data.blobs.BlobScheduler
import com.gabriele.pallino.data.blobs.BlobTransfer
import com.gabriele.pallino.data.logProblem
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * The pictures of the notes going to Pallino Cloud and coming from it, apart from the sync's round
 * (BlobRepository.transfer). A picture the account doesn't have yet is asked again a few times, later each time; then
 * it waits until a note shows it again.
 */
class BlobWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val blobs = (applicationContext as PallinoApp).container.blobs ?: return Result.success()
        val everything = inputData.getBoolean(EVERYTHING, false)
        return runCatching {
            // what was added or asked while it ran goes too, in a few more rounds at most
            var rounds = 0
            var result: BlobTransfer
            do {
                result = blobs.transfer(everything)
                rounds++
            } while (result == BlobTransfer.Done && rounds < 3 && blobs.observeWaiting().first().transfers)
            result
        }.fold(
            { if (it == BlobTransfer.Retry && runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.success() },
            { logProblem("moving the pictures of the notes", it); if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.success() },
        )
    }

    companion object {
        const val EVERYTHING = "everything"
        const val MAX_ATTEMPTS = 6
    }
}

/**
 * [BlobScheduler] on WorkManager: [BlobWorker] once there is a network, and for every picture in advance once there is
 * one that isn't metered (Wi-Fi). Each is one piece of work however many ask.
 */
class WorkBlobScheduler(context: Context) : BlobScheduler {
    private val work = WorkManager.getInstance(context)

    private fun request(network: NetworkType, everything: Boolean) = OneTimeWorkRequestBuilder<BlobWorker>()
        .setConstraints(Constraints.Builder().setRequiredNetworkType(network).build())
        .setInputData(workDataOf(BlobWorker.EVERYTHING to everything))
        .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
        .build()

    override fun enqueue() {
        // one at a time: one running takes what is asked meanwhile in its last round (BlobWorker)
        runCatching { work.enqueueUniqueWork(NOW, ExistingWorkPolicy.KEEP, request(NetworkType.CONNECTED, false)) }
            .onFailure { logProblem("queueing the pictures of the notes", it) }
    }

    override fun prefetch() {
        runCatching { work.enqueueUniqueWork(IN_ADVANCE, ExistingWorkPolicy.KEEP, request(NetworkType.UNMETERED, true)) }
            .onFailure { logProblem("queueing the pictures of the notes", it) }
    }

    override fun cancel() {
        work.cancelUniqueWork(NOW)
        work.cancelUniqueWork(IN_ADVANCE)
    }

    private companion object {
        const val NOW = "pictures"
        const val IN_ADVANCE = "pictures-in-advance"
    }
}
