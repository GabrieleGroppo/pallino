package com.gabriele.pallino.data.sync

/** Durable background scheduling, shared by local changes, network recovery and push hints. */
interface SyncScheduler {
    fun enqueue()
    fun periodic(enabled: Boolean)
    fun cancel()
}
