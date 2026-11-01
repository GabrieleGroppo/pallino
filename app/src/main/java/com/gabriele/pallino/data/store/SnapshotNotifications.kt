package com.gabriele.pallino.data.store

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.snapshots.Snapshot
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The store adapters' flows (snapshotFlow) hear of a change when the snapshot's apply notifications are sent, which
 * Compose does for its frames. Receivers and alarms work with no screen at all: this sends them after every change,
 * on the main thread, as Compose's own manager does. Goes with the store, when the repositories move to Room.
 */
object SnapshotNotifications {
    private val started = AtomicBoolean(false)
    private val main by lazy { Handler(Looper.getMainLooper()) }
    private val send = Runnable { Snapshot.sendApplyNotifications() }

    fun start() {
        if (!started.compareAndSet(false, true)) return
        Snapshot.registerGlobalWriteObserver {
            // many writes in a row: one send, after the last
            main.removeCallbacks(send)
            main.post(send)
        }
    }
}
