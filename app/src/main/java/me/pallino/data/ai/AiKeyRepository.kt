package me.pallino.data.ai

import kotlinx.coroutines.flow.Flow

/**
 * The user's own keys for AI in the cloud (bring your own key), one for each [CloudAi]. They stay on this phone,
 * encrypted, out of backups and of data transfers; a key itself never crosses this interface after it is saved.
 */
interface AiKeyRepository {
    /** The services with a key saved. */
    fun observeKeys(): Flow<Map<CloudAi, SavedAiKey>>

    /** Checks [key] with [service], then saves it in place of the one there was. */
    suspend fun save(service: CloudAi, key: String): SaveAiKeyResult

    suspend fun remove(service: CloudAi)
}
