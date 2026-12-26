package me.pallino.data.ai.remote

import me.pallino.data.ai.AiKeyRepository
import me.pallino.data.ai.CloudAi
import me.pallino.data.ai.SaveAiKeyResult
import me.pallino.data.ai.SavedAiKey
import me.pallino.data.ai.local.AiKeyVault
import me.pallino.data.ai.remote.CloudAiApi.Reply
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** [AiKeyRepository] on an [AiKeyVault] for each service; a key is saved only once its service has accepted it. */
class CheckedAiKeyRepository internal constructor(
    private val vaults: Map<CloudAi, AiKeyVault>,
    private val apis: Map<CloudAi, CloudAiApi>,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : AiKeyRepository {
    /** Null until the vaults are read, when somebody first looks. */
    private val keys = MutableStateFlow<Map<CloudAi, SavedAiKey>?>(null)
    private val lock = Mutex()

    override fun observeKeys(): Flow<Map<CloudAi, SavedAiKey>> = keys.onStart { lock.withLock { read() } }.filterNotNull()

    override suspend fun save(service: CloudAi, key: String): SaveAiKeyResult {
        val typed = key.trim()
        if (typed.isEmpty()) return SaveAiKeyResult.Blank
        return when (val reply = apis.getValue(service).checkKey(typed)) {
            // a key over its quota, or without credit yet, is still a good key
            is Reply.Ok, Reply.RateLimited, Reply.NoCredit -> {
                lock.withLock {
                    val others = read()
                    withContext(io) { vaults.getValue(service).save(typed) }
                    keys.value = others + (service to saved(typed))
                }
                SaveAiKeyResult.Saved
            }
            Reply.KeyRejected -> SaveAiKeyResult.Rejected
            Reply.Offline -> SaveAiKeyResult.Offline
            is Reply.Failed -> SaveAiKeyResult.Failed(reply.status)
        }
    }

    override suspend fun remove(service: CloudAi) = lock.withLock {
        val others = read()
        withContext(io) { vaults.getValue(service).clear() }
        keys.value = others - service
    }

    /** The keys as they are now, read from the vaults the first time. With [lock] held. */
    private suspend fun read(): Map<CloudAi, SavedAiKey> = keys.value ?: withContext(io) {
        buildMap { vaults.forEach { (service, vault) -> vault.load()?.let { put(service, saved(it)) } } }
    }.also { keys.value = it }

    private fun saved(key: String) = SavedAiKey(key.takeLast(4))
}
