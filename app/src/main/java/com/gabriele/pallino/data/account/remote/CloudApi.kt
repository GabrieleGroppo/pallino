package com.gabriele.pallino.data.account.remote

import com.gabriele.pallino.data.account.CloudError
import com.gabriele.pallino.data.account.CloudProfile
import com.gabriele.pallino.data.account.CloudResult
import com.gabriele.pallino.data.remote.CloudHttp
import com.gabriele.pallino.data.remote.CloudJson

/** The account routes of Pallino Cloud's API v1: signing in and out, renewing the session, the profile. */
class CloudApi(private val http: CloudHttp) {
    /** A new session: its tokens, and whom it is for. */
    data class SignedIn(val tokens: SessionTokens, val profile: CloudProfile)

    suspend fun register(server: String, email: String, firstName: String, lastName: String, password: String): CloudResult<Unit> =
        http.call(server, "POST", "/v1/auth/register", body = CloudJson.encodeToString(RegisterRequestDto(email, firstName, lastName, password)),
            errorFor = { status, _ -> if (status == 409) CloudError.EmailTaken else null }) { }

    suspend fun login(server: String, email: String, password: String): CloudResult<SignedIn> =
        http.call(server, "POST", "/v1/auth/login", body = CloudJson.encodeToString(LoginRequestDto(email, password)),
            errorFor = { status, _ -> if (status == 401) CloudError.WrongCredentials else null }) { body ->
            CloudJson.decodeFromString<LoginResponseDto>(body).let { SignedIn(it.toTokens(), it.user.toProfile()) }
        }

    /** A new pair for [refreshToken], which is spent; a 401 (spent, revoked or past its end) is an ended session. */
    suspend fun refresh(server: String, refreshToken: String): CloudResult<SessionTokens> =
        http.call(server, "POST", "/v1/auth/refresh", body = CloudJson.encodeToString(RefreshRequestDto(refreshToken))) { body ->
            CloudJson.decodeFromString<TokensDto>(body).toTokens()
        }

    suspend fun logout(server: String, token: String): CloudResult<Unit> = http.call(server, "POST", "/v1/auth/logout", token) { }

    /**
     * Deletes the account and all the server keeps for it, every session included. A wrong [password] is
     * [CloudError.WrongCredentials] (and nothing is touched), not an ended session.
     */
    suspend fun deleteMe(server: String, token: String, password: String): CloudResult<Unit> =
        http.call(server, "POST", "/v1/users/me/delete", token, CloudJson.encodeToString(DeleteAccountRequestDto(password)),
            errorFor = { status, code -> if (status == 401 && code == "invalid_credentials") CloudError.WrongCredentials else null }) { }

    suspend fun me(server: String, token: String): CloudResult<CloudProfile> =
        http.call(server, "GET", "/v1/users/me", token) { CloudJson.decodeFromString<UserDto>(it).toProfile() }

    suspend fun updateMe(server: String, token: String, firstName: String, lastName: String): CloudResult<CloudProfile> =
        http.call(server, "PATCH", "/v1/users/me", token, CloudJson.encodeToString(ProfileRequestDto(firstName, lastName))) {
            CloudJson.decodeFromString<UserDto>(it).toProfile()
        }
}
