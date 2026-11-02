package com.gabriele.pallino.data.ai

import kotlinx.coroutines.flow.Flow

/**
 * The user's own Google AI Studio key (bring your own key). It stays on this phone, encrypted, out of backups and
 * of data transfers; the key itself never crosses this interface after it is saved.
 */
interface AiKeyRepository {
    fun observeKey(): Flow<SavedAiKey?>

    /** Checks [key] with Google, then saves it in place of the one there was. */
    suspend fun save(key: String): SaveAiKeyResult

    suspend fun remove()
}
