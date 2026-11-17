package com.gabriele.pallino.background

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.gabriele.pallino.PallinoApp
import com.gabriele.pallino.data.spaces.SyncSpacesResult

/**
 * What the scheduler runs, queued or periodic: asks the account whether a sync is due and runs the same one as the
 * foreground when it is. Nothing new and nothing to send is one small request. Room remains the durable queue.
 */
class SyncWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as PallinoApp).container
        val keep = container.keepInSync ?: return Result.success()
        return when (keep.once()) {
            is SyncSpacesResult.Failed -> Result.retry()
            // a text that was resting: again in a while, with the scheduler's growing wait
            SyncSpacesResult.Synced -> if (keep.waiting()) Result.retry() else Result.success()
            SyncSpacesResult.NotSignedIn -> Result.success()
        }
    }
}
