package com.gabriele.pallino.background

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/** Content-free hints; the worker reads authenticated deltas from Pallino Cloud. */
class PallinoMessagingService : FirebaseMessagingService() {
    override fun onMessageReceived(message: RemoteMessage) {
        if (message.data["changed"] == "true") WorkSyncScheduler(this).enqueue()
    }
    override fun onNewToken(token: String) { WorkSyncScheduler(this).enqueue() }
}
