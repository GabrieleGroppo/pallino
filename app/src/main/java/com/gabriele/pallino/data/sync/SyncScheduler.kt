package com.gabriele.pallino.data.sync

import java.time.Duration

/** Durable background scheduling, shared by local changes, network recovery, push hints and the periodic check. */
interface SyncScheduler {
    /** A sync as soon as there is a network, once however many ask; tried again, later each time, while it fails. */
    fun enqueue()

    /**
     * A check about every [every] for as long as it isn't canceled, with the app closed too. Asking again keeps the
     * one already set (and moves it to [every]). The system chooses the moment: with no network or a low battery it
     * waits, and it may come late.
     */
    fun periodic(every: Duration)

    /** Nothing waiting and no periodic check (signed out). */
    fun cancel()
}
