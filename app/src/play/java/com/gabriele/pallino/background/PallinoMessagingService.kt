package com.gabriele.pallino.background

import com.gabriele.pallino.PallinoApp
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/** Content-free hints; the worker reads authenticated deltas from Pallino Cloud. */
class PallinoMessagingService : FirebaseMessagingService() {
    override fun onMessageReceived(message: RemoteMessage) {
        if (message.data["changed"] == "true") scheduler.enqueue()
    }
    override fun onNewToken(token: String) { scheduler.enqueue() }
    private val scheduler get() = (application as PallinoApp).syncScheduler
}
