package me.pallino.data.account

import kotlinx.coroutines.flow.Flow

/** The Pallino Cloud account on this phone: signing in and out, and the profile kept on the server. */
interface AccountRepository {
    fun observeAccount(): Flow<CloudAccount>

    /** Signs in on [server] (its address, "https://…"); the session is kept on the phone until it ends. */
    suspend fun signIn(server: String, email: String, password: String): CloudResult<CloudProfile>

    /** Makes a new account on [server], then signs in with it. */
    suspend fun register(server: String, email: String, firstName: String, lastName: String, password: String): CloudResult<CloudProfile>

    /**
     * Asks [server] to email the account at [email] a link to choose a new password, on a page of the server. Ok says
     * that it was asked, not that there is such an account: the server doesn't tell.
     */
    suspend fun forgotPassword(server: String, email: String): CloudResult<Unit>

    /** Ends the session, on the server too when it can be reached, and forgets it on the phone. */
    suspend fun signOut()

    /**
     * Deletes the Pallino Cloud account and everything the server keeps for it, after the [password] again: every
     * phone is signed out. Nothing on this phone is touched. [CloudError.WrongCredentials] when the password is wrong.
     */
    suspend fun deleteAccount(password: String): CloudResult<Unit>

    /** The profile as the server has it now. */
    suspend fun fetchProfile(): CloudResult<CloudProfile>

    /** Saves a new name on the server; both parts are needed there. */
    suspend fun updateProfile(firstName: String, lastName: String): CloudResult<CloudProfile>
}
