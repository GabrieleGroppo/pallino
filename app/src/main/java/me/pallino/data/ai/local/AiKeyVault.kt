package me.pallino.data.ai.local

import android.content.Context
import androidx.core.content.edit
import me.pallino.data.ai.CloudAi
import me.pallino.data.secure.KeystoreCipher
import me.pallino.data.orNullLogged

/** Where the user's key for one [CloudAi] is kept. Blocking: callers are off the main thread. */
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
class KeystoreAiKeyVault(context: Context, service: CloudAi) : AiKeyVault {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private val cipher = KeystoreCipher(ALIAS)

    /** Its name in [prefs]: Google's is the one of the versions that had no other. */
    private val name = when (service) {
        CloudAi.Google -> "google_ai_studio"
        CloudAi.Mistral -> "mistral"
    }

    override fun load(): String? = prefs.getString(name, null)?.let { runCatching { cipher.decrypt(it) }.orNullLogged("decrypting the AI key") }

    override fun save(key: String) = prefs.edit(commit = true) { putString(name, cipher.encrypt(key)) }

    override fun clear() = prefs.edit(commit = true) { remove(name) }

    private companion object {
        const val FILE = "ai_key"
        const val ALIAS = "pallino_ai_key"
    }
}
