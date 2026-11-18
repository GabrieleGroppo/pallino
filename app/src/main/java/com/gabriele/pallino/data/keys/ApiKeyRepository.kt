package com.gabriele.pallino.data.keys

import com.gabriele.pallino.data.SpaceId
import kotlinx.coroutines.flow.Flow
import java.time.Instant

/**
 * The API keys of the Pallino Cloud account, for a program that acts for it (an MCP server, a script) within what each
 * key is granted, space by space. They live on the server: every operation asks it, and nothing of them is kept on
 * the phone, the secret least of all. Each is main-safe.
 */
interface ApiKeyRepository {
    /**
     * What the signed-in server offers for keys; null when signed out, on a server without keys, or while its
     * capabilities aren't known yet. Again when it changes.
     */
    fun observeOffer(): Flow<KeyOffer?>

    /** The spaces on this phone that are on the account too, the only ones a key can be granted here; again when the sync changes them. */
    fun observeGrantable(): Flow<Set<SpaceId>>

    /** The account's keys, newest first. */
    suspend fun keys(): KeyResult<List<ApiKey>>

    /**
     * A new key called [name], until [expiresAt] (null: it doesn't expire), with [grants] on spaces here, after the
     * account's [password]. A grant without actions is left out.
     */
    suspend fun create(name: String, expiresAt: Instant?, grants: List<KeyGrant>, password: String): KeyResult<NewApiKey>

    /**
     * Changes key [id] in one step, all or nothing: renamed when [name] isn't null; when [grants] isn't null, what it
     * may do on the spaces here becomes [grants], after the account's [password], and its grants on spaces not on this
     * phone stay as they are.
     */
    suspend fun edit(id: ApiKeyId, name: String? = null, grants: List<KeyGrant>? = null, password: String = ""): KeyResult<ApiKey>

    /** Revokes key [id]: its next request is refused. */
    suspend fun revoke(id: ApiKeyId): KeyResult<Unit>
}
