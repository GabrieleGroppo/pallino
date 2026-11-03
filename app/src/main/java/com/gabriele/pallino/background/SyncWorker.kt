package com.gabriele.pallino.background

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.gabriele.pallino.PallinoApp
import com.gabriele.pallino.data.spaces.SyncSpacesResult

/** Runs the same account sync as the foreground. Room remains the durable queue. */
class SyncWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as PallinoApp).container
        return when (container.keepInSync?.once()) {
            is SyncSpacesResult.Failed -> Result.retry()
            else -> Result.success()
        }
    }
}
