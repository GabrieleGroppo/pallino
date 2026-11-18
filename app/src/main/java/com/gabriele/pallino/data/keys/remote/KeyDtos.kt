package com.gabriele.pallino.data.keys.remote

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * The API key routes of Pallino Cloud's API v1 (/v1/keys, API.md «Chiavi API») as they travel. Spaces are their ids on
 * the account, kinds and actions the server's names; times are ISO-8601 text. Only ApiKeysApi and the repository
 * use them.
 */

/** What a key may do in one space: for each kind ("project", "note", "task"), its actions. */
@Serializable
internal data class KeyGrantDto(@SerialName("space_id") val spaceId: String, val actions: Map<String, List<String>> = emptyMap())

/** A key as the account lists it; [secret] only in the answer that makes it. */
@Serializable
internal data class KeyDto(
    val id: String,
    val name: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("expires_at") val expiresAt: String? = null,
    @SerialName("last_used_at") val lastUsedAt: String? = null,
    val expired: Boolean = false,
    val grants: List<KeyGrantDto> = emptyList(),
    val secret: String? = null,
)

/** POST /v1/keys. */
@Serializable
internal data class CreateKeyDto(
    val name: String,
    val password: String,
    @SerialName("expires_at") val expiresAt: String?,
    val grants: List<KeyGrantDto>,
)

/**
 * PATCH /v1/keys/{key}: [name] renames; [grants] replaces them all, with the [password]. What is null isn't sent: the
 * server refuses fields it doesn't expect.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
internal data class EditKeyDto(
    @EncodeDefault(EncodeDefault.Mode.NEVER) val name: String? = null,
    @EncodeDefault(EncodeDefault.Mode.NEVER) val password: String? = null,
    @EncodeDefault(EncodeDefault.Mode.NEVER) val grants: List<KeyGrantDto>? = null,
)
