package me.pallino.data.account.remote

import me.pallino.data.account.AccountRepository
import me.pallino.data.account.CloudAccount
import me.pallino.data.account.CloudProfile
import me.pallino.data.account.CloudResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** [AccountRepository] on Pallino Cloud's API, with the tokens in [session]. Signing in and out one at a time. */
class CloudAccountRepository(private val api: CloudApi, private val session: MutableCloudSession) : AccountRepository {
    private val lock = Mutex()

    override fun observeAccount(): Flow<CloudAccount> = session.account

    override suspend fun signIn(server: String, email: String, password: String): CloudResult<CloudProfile> = lock.withLock {
        val address = server.trim().trimEnd('/')
        when (val r = api.login(address, email.trim(), password)) {
            is CloudResult.Ok -> {
                session.start(address, r.value)
                CloudResult.Ok(r.value.profile)
            }
            is CloudResult.Failed -> r
        }
    }

    override suspend fun register(server: String, email: String, firstName: String, lastName: String, password: String): CloudResult<CloudProfile> {
        val made = lock.withLock { api.register(server.trim().trimEnd('/'), email.trim(), firstName.trim(), lastName.trim(), password) }
        return if (made is CloudResult.Failed) made else signIn(server, email, password)
    }

    override suspend fun forgotPassword(server: String, email: String): CloudResult<Unit> =
        api.forgotPassword(server.trim().trimEnd('/'), email.trim())

    override suspend fun signOut() = lock.withLock {
        // ends the session on the server too when it can be reached; forgotten here either way
        if (session.account.value is CloudAccount.SignedIn) session.authorized { server, token -> api.logout(server, token) }
        session.forget()
    }

    override suspend fun deleteAccount(password: String): CloudResult<Unit> = lock.withLock {
        val result = session.authorized { server, token -> api.deleteMe(server, token, password) }
        // the server ended every session with the account: nothing to sign out of
        if (result is CloudResult.Ok) session.forget()
        result
    }

    override suspend fun fetchProfile(): CloudResult<CloudProfile> = remembered(session.authorized { server, token -> api.me(server, token) })

    override suspend fun updateProfile(firstName: String, lastName: String): CloudResult<CloudProfile> =
        remembered(session.authorized { server, token -> api.updateMe(server, token, firstName.trim(), lastName.trim()) })

    /** What the server said the profile is becomes the one kept. */
    private fun remembered(result: CloudResult<CloudProfile>): CloudResult<CloudProfile> {
        if (result is CloudResult.Ok) session.profileSeen(result.value)
        return result
    }
}
