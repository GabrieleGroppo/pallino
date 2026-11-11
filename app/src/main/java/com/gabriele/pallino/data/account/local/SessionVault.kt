package com.gabriele.pallino.data.account.local

import android.content.Context
import androidx.core.content.edit
import com.gabriele.pallino.data.account.CloudProfile
import com.gabriele.pallino.data.secure.KeystoreCipher
import java.time.Instant
import com.gabriele.pallino.data.orNullLogged

/**
 * The Pallino Cloud session kept on the phone: the server, whom it is for, and its tokens while they last. [token]
 * is the access token, until [expiresAt]; [refreshToken] renews both until [refreshExpiresAt]. A session saved before
 * renewals has no refresh token: it lasts until its access token ends.
 */
data class SavedSession(
    val server: String,
    val profile: CloudProfile,
    val token: String?,
    val expiresAt: Instant?,
    val refreshToken: String? = null,
    val refreshExpiresAt: Instant? = null,
)

/** Where the session is kept. */
interface SessionVault {
    fun load(): SavedSession?
    fun save(session: SavedSession)
    fun clear()
}

/**
 * [SessionVault] in the app's private preferences, with the token encrypted by a key that never leaves the Android
 * Keystore. The preferences are left out of backups (res/xml backup rules), and a token that can't be decrypted
 * (a restored file, a new key) counts as an ended session. Both tokens are encrypted, each with its own IV.
 */
class KeystoreSessionVault(context: Context) : SessionVault {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private val cipher = KeystoreCipher(ALIAS)

    override fun load(): SavedSession? {
        val server = prefs.getString(SERVER, null) ?: return null
        val email = prefs.getString(EMAIL, null) ?: return null
        val profile = CloudProfile(email, prefs.getString(FIRST, "").orEmpty(), prefs.getString(LAST, "").orEmpty(), prefs.getString("user_id", "").orEmpty())
        val token = prefs.getString(TOKEN, null)?.let { runCatching { cipher.decrypt(it) }.orNullLogged("decrypting the session") }
        val expiresAt = prefs.getLong(EXPIRES, 0).takeIf { it > 0 }?.let(Instant::ofEpochMilli)
        val refresh = prefs.getString(REFRESH, null)?.let { runCatching { cipher.decrypt(it) }.orNullLogged("decrypting the session") }
        val refreshExpiresAt = prefs.getLong(REFRESH_EXPIRES, 0).takeIf { it > 0 }?.let(Instant::ofEpochMilli)
        return SavedSession(server, profile, token, expiresAt, refresh, refreshExpiresAt)
    }

    // written to disk before it returns: a renewed pair replaces the spent one, which the server won't take again
    override fun save(session: SavedSession) = prefs.edit(commit = true) {
        putString(SERVER, session.server)
        putString("user_id", session.profile.id)
        putString(EMAIL, session.profile.email)
        putString(FIRST, session.profile.firstName)
        putString(LAST, session.profile.lastName)
        if (session.token == null) remove(TOKEN) else putString(TOKEN, cipher.encrypt(session.token))
        if (session.expiresAt == null) remove(EXPIRES) else putLong(EXPIRES, session.expiresAt.toEpochMilli())
        if (session.refreshToken == null) remove(REFRESH) else putString(REFRESH, cipher.encrypt(session.refreshToken))
        if (session.refreshExpiresAt == null) remove(REFRESH_EXPIRES) else putLong(REFRESH_EXPIRES, session.refreshExpiresAt.toEpochMilli())
    }

    override fun clear() = prefs.edit(commit = true) { clear() }

    private companion object {
        const val FILE = "cloud_session"
        const val ALIAS = "pallino_cloud_session"
        const val SERVER = "server"
        const val EMAIL = "email"
        const val FIRST = "first_name"
        const val LAST = "last_name"
        const val TOKEN = "token"
        const val EXPIRES = "expires_at"
        const val REFRESH = "refresh_token"
        const val REFRESH_EXPIRES = "refresh_expires_at"
    }
}
