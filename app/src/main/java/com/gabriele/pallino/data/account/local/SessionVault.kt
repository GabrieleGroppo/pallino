package com.gabriele.pallino.data.account.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import com.gabriele.pallino.data.account.CloudProfile
import java.security.KeyStore
import java.time.Instant
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** The Pallino Cloud session kept on the phone: the server, whom it is for, and the token while it lasts. */
data class SavedSession(val server: String, val profile: CloudProfile, val token: String?, val expiresAt: Instant?)

/** Where the session is kept. */
interface SessionVault {
    fun load(): SavedSession?
    fun save(session: SavedSession)
    fun clear()
}

/**
 * [SessionVault] in the app's private preferences, with the token encrypted by a key that never leaves the Android
 * Keystore. The preferences are left out of backups (res/xml backup rules), and a token that can't be decrypted
 * (a restored file, a new key) counts as an ended session.
 */
class KeystoreSessionVault(context: Context) : SessionVault {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    override fun load(): SavedSession? {
        val server = prefs.getString(SERVER, null) ?: return null
        val email = prefs.getString(EMAIL, null) ?: return null
        val profile = CloudProfile(email, prefs.getString(FIRST, "").orEmpty(), prefs.getString(LAST, "").orEmpty())
        val token = prefs.getString(TOKEN, null)?.let { runCatching { decrypt(it) }.getOrNull() }
        val expiresAt = prefs.getLong(EXPIRES, 0).takeIf { it > 0 }?.let(Instant::ofEpochMilli)
        return SavedSession(server, profile, token, expiresAt)
    }

    override fun save(session: SavedSession) = prefs.edit {
        putString(SERVER, session.server)
        putString(EMAIL, session.profile.email)
        putString(FIRST, session.profile.firstName)
        putString(LAST, session.profile.lastName)
        if (session.token == null) remove(TOKEN) else putString(TOKEN, encrypt(session.token))
        if (session.expiresAt == null) remove(EXPIRES) else putLong(EXPIRES, session.expiresAt.toEpochMilli())
    }

    override fun clear() = prefs.edit { clear() }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    private fun encrypt(text: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key()) }
        val sealed = cipher.iv + cipher.doFinal(text.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(sealed, Base64.NO_WRAP)
    }

    private fun decrypt(text: String): String {
        val sealed = Base64.decode(text, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, sealed, 0, IV_SIZE))
        return cipher.doFinal(sealed, IV_SIZE, sealed.size - IV_SIZE).toString(Charsets.UTF_8)
    }

    private companion object {
        const val FILE = "cloud_session"
        const val KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "pallino_cloud_session"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_SIZE = 12
        const val SERVER = "server"
        const val EMAIL = "email"
        const val FIRST = "first_name"
        const val LAST = "last_name"
        const val TOKEN = "token"
        const val EXPIRES = "expires_at"
    }
}
