package com.gabriele.pallino.data.account.remote

import com.gabriele.pallino.data.account.AccountRepository
import com.gabriele.pallino.data.account.CloudAccount
import com.gabriele.pallino.data.account.CloudError
import com.gabriele.pallino.data.account.CloudProfile
import com.gabriele.pallino.data.account.CloudResult
import com.gabriele.pallino.data.account.local.SavedSession
import com.gabriele.pallino.data.account.local.SessionVault
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock

/** [AccountRepository] on Pallino Cloud's API, with the session in [vault]. One call at a time. */
class CloudAccountRepository(
    private val api: CloudApi,
    private val vault: SessionVault,
    private val clock: Clock = Clock.systemUTC(),
) : AccountRepository {
    private val lock = Mutex()
    private val state = MutableStateFlow(stateOf(vault.load()))

    private fun stateOf(saved: SavedSession?): CloudAccount = when {
        saved == null -> CloudAccount.SignedOut
        saved.token != null && saved.expiresAt?.isAfter(clock.instant()) == true -> CloudAccount.SignedIn(saved.server, saved.profile)
        else -> CloudAccount.Expired(saved.server, saved.profile.email)
    }

    override fun observeAccount(): Flow<CloudAccount> = state

    override suspend fun signIn(server: String, email: String, password: String): CloudResult<CloudProfile> = lock.withLock {
        val address = server.trim().trimEnd('/')
        when (val r = api.login(address, email.trim(), password)) {
            is CloudResult.Ok -> {
                remember(SavedSession(address, r.value.profile, r.value.token, r.value.expiresAt))
                CloudResult.Ok(r.value.profile)
            }
            is CloudResult.Failed -> r
        }
    }

    override suspend fun register(server: String, email: String, firstName: String, lastName: String, password: String): CloudResult<CloudProfile> {
        val made = lock.withLock { api.register(server.trim().trimEnd('/'), email.trim(), firstName.trim(), lastName.trim(), password) }
        return if (made is CloudResult.Failed) made else signIn(server, email, password)
    }

    override suspend fun signOut() = lock.withLock {
        vault.load()?.let { saved -> saved.token?.let { api.logout(saved.server, it) } }
        vault.clear()
        state.value = CloudAccount.SignedOut
    }

    override suspend fun fetchProfile(): CloudResult<CloudProfile> = withSession { saved, token -> api.me(saved.server, token) }

    override suspend fun updateProfile(firstName: String, lastName: String): CloudResult<CloudProfile> =
        withSession { saved, token -> api.updateMe(saved.server, token, firstName.trim(), lastName.trim()) }

    /** [call] with the session there is; what it returns becomes the profile kept, and an ended session ends here too. */
    private suspend fun withSession(call: suspend (SavedSession, String) -> CloudResult<CloudProfile>): CloudResult<CloudProfile> = lock.withLock {
        val saved = vault.load()
        val token = saved?.token
        if (saved == null || token == null || saved.expiresAt?.isAfter(clock.instant()) != true) {
            saved?.let(::expire)
            return@withLock CloudResult.Failed(CloudError.SessionEnded)
        }
        val result = call(saved, token)
        when {
            result is CloudResult.Ok -> remember(saved.copy(profile = result.value))
            result is CloudResult.Failed && result.error == CloudError.SessionEnded -> expire(saved)
        }
        result
    }

    private fun remember(session: SavedSession) {
        vault.save(session)
        state.value = stateOf(session)
    }

    /** The session has ended: who it was for stays, to sign in again. */
    private fun expire(saved: SavedSession) {
        vault.save(saved.copy(token = null, expiresAt = null))
        state.value = CloudAccount.Expired(saved.server, saved.profile.email)
    }
}
