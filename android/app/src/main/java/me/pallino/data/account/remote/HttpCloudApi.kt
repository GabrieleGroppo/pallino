package me.pallino.data.account.remote

import me.pallino.data.account.CloudError
import me.pallino.data.account.CloudProfile
import me.pallino.data.account.CloudResult
import me.pallino.data.remote.CloudHttp
import me.pallino.data.remote.CloudJson

/** [CloudApi] over HTTP, as JSON. */
class HttpCloudApi(private val http: CloudHttp) : CloudApi {
    override suspend fun register(server: String, email: String, firstName: String, lastName: String, password: String): CloudResult<Unit> =
        http.call(server, "POST", "/v1/auth/register", body = CloudJson.encodeToString(RegisterRequestDto(email, firstName, lastName, password)),
            errorFor = { status, _ -> if (status == 409) CloudError.EmailTaken else null }) { }

    override suspend fun login(server: String, email: String, password: String): CloudResult<CloudApi.SignedIn> =
        http.call(server, "POST", "/v1/auth/login", body = CloudJson.encodeToString(LoginRequestDto(email, password)),
            errorFor = { status, _ -> if (status == 401) CloudError.WrongCredentials else null }) { body ->
            CloudJson.decodeFromString<LoginResponseDto>(body).let { CloudApi.SignedIn(it.toTokens(), it.user.toProfile()) }
        }

    override suspend fun forgotPassword(server: String, email: String): CloudResult<Unit> =
        http.call(server, "POST", "/v1/auth/password/forgot", body = CloudJson.encodeToString(ForgotPasswordRequestDto(email)),
            // 503 disabled: a server that sends no email; 404: one from before this
            errorFor = { status, code ->
                if (status == 404 || code == "disabled") CloudError.Rejected("This server can't send emails: ask whoever runs it") else null
            }) { }

    override suspend fun refresh(server: String, refreshToken: String): CloudResult<SessionTokens> =
        http.call(server, "POST", "/v1/auth/refresh", body = CloudJson.encodeToString(RefreshRequestDto(refreshToken))) { body ->
            CloudJson.decodeFromString<TokensDto>(body).toTokens()
        }

    override suspend fun logout(server: String, token: String): CloudResult<Unit> = http.call(server, "POST", "/v1/auth/logout", token) { }

    override suspend fun deleteMe(server: String, token: String, password: String): CloudResult<Unit> =
        http.call(server, "POST", "/v1/users/me/delete", token, CloudJson.encodeToString(DeleteAccountRequestDto(password)),
            errorFor = { status, code -> if (status == 401 && code == "invalid_credentials") CloudError.WrongCredentials else null }) { }

    override suspend fun me(server: String, token: String): CloudResult<CloudProfile> =
        http.call(server, "GET", "/v1/users/me", token) { CloudJson.decodeFromString<UserDto>(it).toProfile() }

    override suspend fun updateMe(server: String, token: String, firstName: String, lastName: String): CloudResult<CloudProfile> =
        http.call(server, "PATCH", "/v1/users/me", token, CloudJson.encodeToString(ProfileRequestDto(firstName, lastName))) {
            CloudJson.decodeFromString<UserDto>(it).toProfile()
        }
}
