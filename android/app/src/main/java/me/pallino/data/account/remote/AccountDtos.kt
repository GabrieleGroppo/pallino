package me.pallino.data.account.remote

import me.pallino.data.account.CloudProfile
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant

/*
 * The account routes of Pallino Cloud's API v1 as they travel: what the app sends and reads, apart from its own
 * models. Only CloudApi uses them; times are ISO-8601 text on the wire, Instants once read.
 */

@Serializable
internal data class RegisterRequestDto(
    val email: String,
    @SerialName("first_name") val firstName: String,
    @SerialName("last_name") val lastName: String,
    val password: String,
)

@Serializable
internal data class LoginRequestDto(val email: String, val password: String)

@Serializable
internal data class ForgotPasswordRequestDto(val email: String)

/** POST /v1/users/me/delete: the password, asked again. */
@Serializable
internal data class DeleteAccountRequestDto(val password: String)

@Serializable
internal data class RefreshRequestDto(@SerialName("refresh_token") val refreshToken: String)

@Serializable
internal data class ProfileRequestDto(@SerialName("first_name") val firstName: String, @SerialName("last_name") val lastName: String)

@Serializable
internal data class UserDto(
    val id: String,
    val email: String,
    @SerialName("first_name") val firstName: String,
    @SerialName("last_name") val lastName: String,
) {
    fun toProfile() = CloudProfile(email, firstName, lastName, id)
}

/** What refresh returns: a new pair, the old one is spent. */
@Serializable
internal data class TokensDto(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String,
    @SerialName("expires_at") val expiresAt: String,
    @SerialName("refresh_expires_at") val refreshExpiresAt: String,
) {
    fun toTokens() = SessionTokens(accessToken, Instant.parse(expiresAt), refreshToken, Instant.parse(refreshExpiresAt))
}

/** What login returns: the tokens, and whom they are for. */
@Serializable
internal data class LoginResponseDto(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String,
    @SerialName("expires_at") val expiresAt: String,
    @SerialName("refresh_expires_at") val refreshExpiresAt: String,
    val user: UserDto,
) {
    fun toTokens() = TokensDto(accessToken, refreshToken, expiresAt, refreshExpiresAt).toTokens()
}
