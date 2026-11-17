package com.gabriele.pallino.data.ai.local

import android.content.Context
import androidx.core.content.edit
import com.gabriele.pallino.data.secure.KeystoreCipher
import com.gabriele.pallino.data.orNullLogged

/** Where the user's Google AI Studio key is kept. Blocking: callers are off the main thread. */
interface AiKeyVault {
    fun load(): String?
    fun save(key: String)
    fun clear()
}

/**
 * [AiKeyVault] in the app's private preferences, the key encrypted by one that never leaves the Android Keystore.
 * The file is left out of Android's backups and device transfers (res/xml rules) and Pallino's backups don't carry
 * it: on another phone the key is typed again. One that can't be decrypted counts as no key.
 */
class KeystoreAiKeyVault(context: Context) : AiKeyVault {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private val cipher = KeystoreCipher(ALIAS)

    override fun load(): String? = prefs.getString(KEY, null)?.let { runCatching { cipher.decrypt(it) }.orNullLogged("decrypting the AI key") }

    override fun save(key: String) = prefs.edit(commit = true) { putString(KEY, cipher.encrypt(key)) }

    override fun clear() = prefs.edit(commit = true) { clear() }

    private companion object {
        const val FILE = "ai_key"
        const val ALIAS = "pallino_ai_key"
        const val KEY = "google_ai_studio"
    }
}
