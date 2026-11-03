package com.gabriele.pallino.background

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.gabriele.pallino.data.sync.SyncScheduler
import java.util.concurrent.TimeUnit

class WorkSyncScheduler(context: Context) : SyncScheduler {
    private val work = WorkManager.getInstance(context)
    private val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
    override fun enqueue() {
        work.enqueueUniqueWork("account-sync", ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(constraints).setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build())
    }
    override fun periodic(enabled: Boolean) {
        if (!enabled) work.cancelUniqueWork("account-sync-periodic")
        else work.enqueueUniquePeriodicWork("account-sync-periodic", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES).setConstraints(constraints).build())
    }
    override fun cancel() { work.cancelUniqueWork("account-sync"); work.cancelUniqueWork("account-sync-periodic") }
}
