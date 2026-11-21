package com.gabriele.pallino.background

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequest
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.gabriele.pallino.data.sync.SyncScheduler
import java.time.Duration
import java.util.concurrent.TimeUnit

/**
 * [SyncScheduler] on WorkManager: the work outlasts the app's process and the phone restarting, and runs
 * [SyncWorker]. Both kinds wait for a network; the periodic check also for a battery that isn't low.
 */
class WorkSyncScheduler(context: Context) : SyncScheduler {
    private val work = WorkManager.getInstance(context)
    private val connected = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    override fun enqueue() {
        work.enqueueUniqueWork(ONCE, ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(connected).setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build())
    }

    override fun periodic(every: Duration) {
        // WorkManager's shortest period is a quarter of an hour
        val minutes = every.toMinutes().coerceAtLeast(TimeUnit.MILLISECONDS.toMinutes(PeriodicWorkRequest.MIN_PERIODIC_INTERVAL_MILLIS))
        val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).setRequiresBatteryNotLow(true).build()
        // anywhere in the last third of each period, so that the system can run it together with other work.
        // UPDATE: the check already set keeps its turn and takes this period (an install that had another one)
        work.enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<SyncWorker>(minutes, TimeUnit.MINUTES, minutes / 3, TimeUnit.MINUTES).setConstraints(constraints).build())
    }

    override fun cancel() {
        work.cancelUniqueWork(ONCE)
        work.cancelUniqueWork(PERIODIC)
    }

    private companion object {
        const val ONCE = "account-sync"
        const val PERIODIC = "account-sync-periodic"
    }
}
