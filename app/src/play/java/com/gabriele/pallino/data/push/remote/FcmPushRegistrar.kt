package com.gabriele.pallino.data.push.remote

import android.content.Context
import com.gabriele.pallino.BuildConfig
import com.gabriele.pallino.data.account.CloudAccount
import com.gabriele.pallino.data.account.CloudResult
import com.gabriele.pallino.data.account.remote.CloudSession
import com.gabriele.pallino.data.push.PushRegistrar
import com.gabriele.pallino.data.sync.CapabilitiesRepository
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.resume

/**
 * [PushRegistrar] on Firebase Messaging, made only after signing in and only for a server whose pushes come from this
 * build's Firebase project ([CapabilitiesRepository]); the token goes to the session through [devices].
 */
internal class FcmPushRegistrar(private val context: Context, private val session: CloudSession,
    private val capabilities: CapabilitiesRepository, private val devices: DevicesApi) : PushRegistrar {
    private val lock = Mutex()
    private var registered: String? = null
    override suspend fun register(): Boolean = lock.withLock {
        val who = session.account.value as? CloudAccount.SignedIn ?: return@withLock false
        if (BuildConfig.FIREBASE_APP_ID.isEmpty() || BuildConfig.FIREBASE_API_KEY.isEmpty()) return@withLock false
        val offered = capabilities.capabilities()
        if (offered !is CloudResult.Ok || offered.value.pushProjectId != BuildConfig.FIREBASE_PROJECT_ID) return@withLock false
        if (session.account.value != who) return@withLock false
        val app = FirebaseApp.getApps(context).firstOrNull() ?: FirebaseApp.initializeApp(context, FirebaseOptions.Builder()
            .setApplicationId(BuildConfig.FIREBASE_APP_ID).setApiKey(BuildConfig.FIREBASE_API_KEY)
            .setProjectId(BuildConfig.FIREBASE_PROJECT_ID).setGcmSenderId(BuildConfig.FIREBASE_SENDER_ID).build())
        val token = suspendCancellableCoroutine<String?> { continuation ->
            FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
                if (continuation.isActive) continuation.resume(if (task.isSuccessful) task.result else null)
            }
        } ?: return@withLock false
        if (session.account.value != who) return@withLock false
        val result = session.authorized { server, access ->
            val key = "$server|$access|$token"
            if (registered == key) CloudResult.Ok(Unit)
            else devices.register(server, access, token).also { if (it is CloudResult.Ok) registered = key }
        }
        result is CloudResult.Ok
    }
}
