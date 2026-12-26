package me.pallino.data.account.remote

import me.pallino.data.account.CloudError
import me.pallino.data.account.CloudProfile
import me.pallino.data.account.CloudResult

/**
 * The account routes of Pallino Cloud's API v1: signing in and out, renewing the session, the profile. What the
 * session and the account's repository ask of the server; [HttpCloudApi] is the one that travels.
 */
interface CloudApi {
    /** A new session: its tokens, and whom it is for. */
    data class SignedIn(val tokens: SessionTokens, val profile: CloudProfile)

    /** A new account; [CloudError.EmailTaken] when the address has one. */
    suspend fun register(server: String, email: String, firstName: String, lastName: String, password: String): CloudResult<Unit>

    /** A new session; [CloudError.WrongCredentials] when the address or the password is wrong. */
    suspend fun login(server: String, email: String, password: String): CloudResult<SignedIn>

    /** Asks for a link to a new password, sent to [email] if it has an account; the answer is the same if it hasn't. */
    suspend fun forgotPassword(server: String, email: String): CloudResult<Unit>

    /**
     * A new pair for [refreshToken], which is spent. Asked again with a spent token, it is a new pair too while the
     * pair made from it hasn't been used; a 401 (spent after that, revoked or past its end) is an ended session.
     */
    suspend fun refresh(server: String, refreshToken: String): CloudResult<SessionTokens>

    /** Ends the session of [token] on the server, its refresh token included. */
    suspend fun logout(server: String, token: String): CloudResult<Unit>

    /**
     * Deletes the account and all the server keeps for it, every session included. A wrong [password] is
     * [CloudError.WrongCredentials] (and nothing is touched), not an ended session.
     */
    suspend fun deleteMe(server: String, token: String, password: String): CloudResult<Unit>

    /** The profile as the server has it. */
    suspend fun me(server: String, token: String): CloudResult<CloudProfile>

    /** Saves a new name; the answer is the profile as the server has it after. */
    suspend fun updateMe(server: String, token: String, firstName: String, lastName: String): CloudResult<CloudProfile>
}
