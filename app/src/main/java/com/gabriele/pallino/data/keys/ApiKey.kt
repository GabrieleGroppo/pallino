package com.gabriele.pallino.data.keys

import com.gabriele.pallino.data.SpaceId
import java.time.Instant

/** An API key's id on the account. */
@JvmInline value class ApiKeyId(val value: String)

/** A kind of content a key may reach in a space, in the order to show them. */
enum class KeyKind { Task, Note, Project }

/**
 * Something a key may do with a kind of content, as the server names it ("read", "create", "edit", "complete"…):
 * its capabilities list them kind by kind ([KeyOffer.actions]). Any action but [Read] and [Create] needs [Read] on the
 * same kind (logic/keys says so).
 */
@JvmInline value class KeyAction(val name: String) {
    companion object {
        val Read = KeyAction("read")
        val Create = KeyAction("create")
    }
}

/** What a key may do in [space], kind by kind; a kind that isn't there is out of its reach. */
data class KeyGrant(val space: SpaceId, val actions: Map<KeyKind, Set<KeyAction>>)

/**
 * A key of the account as it is listed, never with its secret. [grants] are those on spaces on this phone;
 * [otherSpaces] how many spaces it reaches that aren't here (they stay as they are when its grants change here). An
 * [expired] key is refused until it is revoked; [lastUsedAt] moves at most once a minute.
 */
data class ApiKey(
    val id: ApiKeyId,
    val name: String,
    val createdAt: Instant,
    val expiresAt: Instant?,
    val lastUsedAt: Instant?,
    val expired: Boolean,
    val grants: List<KeyGrant>,
    val otherSpaces: Int = 0,
)

/** A key just made, and its [secret]: shown now and never again, as the server keeps only its fingerprint. */
data class NewApiKey(val key: ApiKey, val secret: String)

/**
 * API keys as the signed-in server offers them: at most [maxKeys] per account, and for each kind the actions a key
 * may be granted, in the order to show them.
 */
data class KeyOffer(val maxKeys: Int, val actions: Map<KeyKind, List<KeyAction>>)
