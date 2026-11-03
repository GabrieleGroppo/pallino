package com.gabriele.pallino.data.account.remote

import com.gabriele.pallino.data.account.CloudAccount
import com.gabriele.pallino.data.account.CloudError
import com.gabriele.pallino.data.account.CloudProfile
import com.gabriele.pallino.data.account.CloudResult
import com.gabriele.pallino.data.account.local.SavedSession
import com.gabriele.pallino.data.account.local.SessionVault
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.Duration

/**
 * The Pallino Cloud session on this phone, the one owner of its tokens: every call that is the user's goes through
 * [authorized]. An access token lasts 15 minutes; shortly before it ends, or when the server says it has, the refresh
 * token renews both (the server rotates them, and a spent refresh token used again ends the session). Renewals happen
 * one at a time: whoever waits for one uses the pair it brought. The session ends only when the server refuses the
 * refresh (90 days without the app, a password changed, a sign-out elsewhere): who it was for stays, to sign in
 * again, and nothing on the phone is touched. No network is not an ended session.
 */
class CloudSession(private val api: CloudApi, private val vault: SessionVault, private val clock: Clock = Clock.systemUTC()) {
    private val renewing = Mutex()
    private val state = MutableStateFlow(stateOf(vault.load()))

    val account: StateFlow<CloudAccount> = state

    fun start(server: String, signedIn: CloudApi.SignedIn) = remember(
        SavedSession(server, signedIn.profile, signedIn.tokens.access, signedIn.tokens.accessExpiresAt,
            signedIn.tokens.refresh, signedIn.tokens.refreshExpiresAt),
    )

    /** The profile as the server has it now: what the phone was last in step with. */
    fun profileSeen(profile: CloudProfile) {
        vault.load()?.let { remember(it.copy(profile = profile)) }
    }

    fun forget() {
        vault.clear()
        state.value = CloudAccount.SignedOut
    }

    /**
     * [call] with a valid access token for the session's server: renewed first when it is about to end, and once more
     * if the server says it has (then [call] runs again, once). [CloudError.SessionEnded] when there is no session or
     * the server ended it.
     */
    suspend fun <T> authorized(call: suspend (server: String, token: String) -> CloudResult<T>): CloudResult<T> {
        val saved = vault.load() ?: return CloudResult.Failed(CloudError.SessionEnded)
        val fresh = when (val r = if (usable(saved)) CloudResult.Ok(saved) else renew(saved)) {
            is CloudResult.Ok -> r.value
            is CloudResult.Failed -> return r
        }
        val first = call(fresh.server, fresh.token!!)
        if (!(first is CloudResult.Failed && first.error == CloudError.SessionEnded)) return first
        val renewed = when (val r = renew(fresh)) {
            is CloudResult.Ok -> r.value
            is CloudResult.Failed -> return r
        }
        val second = call(renewed.server, renewed.token!!)
        // a pair just renewed and refused: the session was ended on the server
        if (second is CloudResult.Failed && second.error == CloudError.SessionEnded) expire(renewed)
        return second
    }

    /** An access token that lasts at least [MARGIN] more. */
    private fun usable(s: SavedSession) = s.token != null && s.expiresAt?.isAfter(clock.instant().plus(MARGIN)) == true

    /** A renewed session, unless another call renewed it since [seen] was read. */
    private suspend fun renew(seen: SavedSession): CloudResult<SavedSession> = renewing.withLock {
        val saved = vault.load() ?: return@withLock CloudResult.Failed(CloudError.SessionEnded)
        if (saved.server != seen.server || saved.profile.id != seen.profile.id || saved.profile.email != seen.profile.email) return@withLock CloudResult.Failed(CloudError.SessionEnded)
        if (saved.token != seen.token && usable(saved)) return@withLock CloudResult.Ok(saved)
        val refresh = saved.refreshToken
        if (refresh == null || saved.refreshExpiresAt?.isAfter(clock.instant()) != true) {
            expire(saved)
            return@withLock CloudResult.Failed(CloudError.SessionEnded)
        }
        when (val r = api.refresh(saved.server, refresh)) {
            is CloudResult.Ok -> {
                val renewed = saved.copy(token = r.value.access, expiresAt = r.value.accessExpiresAt,
                    refreshToken = r.value.refresh, refreshExpiresAt = r.value.refreshExpiresAt)
                remember(renewed)
                CloudResult.Ok(renewed)
            }
            is CloudResult.Failed -> {
                if (r.error == CloudError.SessionEnded) expire(saved)
                r
            }
        }
    }

    private fun stateOf(saved: SavedSession?): CloudAccount {
        val now = clock.instant()
        return when {
            saved == null -> CloudAccount.SignedOut
            saved.refreshToken != null && saved.refreshExpiresAt?.isAfter(now) == true -> CloudAccount.SignedIn(saved.server, saved.profile)
            // saved before renewals: it lasts as long as its access token
            saved.refreshToken == null && saved.token != null && saved.expiresAt?.isAfter(now) == true ->
                CloudAccount.SignedIn(saved.server, saved.profile)
            else -> CloudAccount.Expired(saved.server, saved.profile.email)
        }
    }

    private fun remember(session: SavedSession) {
        vault.save(session)
        state.value = stateOf(session)
    }

    /** The session has ended: who it was for stays, to sign in again. */
    private fun expire(saved: SavedSession) {
        vault.save(saved.copy(token = null, expiresAt = null, refreshToken = null, refreshExpiresAt = null))
        state.value = CloudAccount.Expired(saved.server, saved.profile.email)
    }

    private companion object {
        /** Renewed a little before the end, so that a call doesn't start with a token about to be refused. */
        val MARGIN: Duration = Duration.ofSeconds(60)
    }
}
