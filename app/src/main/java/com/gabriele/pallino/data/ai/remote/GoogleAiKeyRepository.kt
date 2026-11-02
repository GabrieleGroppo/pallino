package com.gabriele.pallino.data.ai.remote

import com.gabriele.pallino.data.ai.AiKeyRepository
import com.gabriele.pallino.data.ai.SaveAiKeyResult
import com.gabriele.pallino.data.ai.SavedAiKey
import com.gabriele.pallino.data.ai.local.AiKeyVault
import com.gabriele.pallino.data.remote.HttpTransport
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** [AiKeyRepository] on the [AiKeyVault]; a key is saved only once Google has accepted it. */
class GoogleAiKeyRepository internal constructor(
    private val vault: AiKeyVault,
    private val api: GeminiApi,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : AiKeyRepository {
    constructor(vault: AiKeyVault, transport: HttpTransport) : this(vault, GeminiApi(transport))

    private val key = MutableStateFlow<SavedAiKey?>(null)
    private val lock = Mutex()
    private var loaded = false

    override fun observeKey(): Flow<SavedAiKey?> = key.onStart {
        lock.withLock {
            if (!loaded) {
                key.value = withContext(io) { vault.load() }?.let(::saved)
                loaded = true
            }
        }
    }

    override suspend fun save(key: String): SaveAiKeyResult {
        val typed = key.trim()
        if (typed.isEmpty()) return SaveAiKeyResult.Blank
        return when (val reply = api.checkKey(typed)) {
            // a key over its quota is still a good key
            is GeminiApi.Reply.Ok, GeminiApi.Reply.RateLimited -> {
                lock.withLock {
                    withContext(io) { vault.save(typed) }
                    this.key.value = saved(typed)
                    loaded = true
                }
                SaveAiKeyResult.Saved
            }
            GeminiApi.Reply.KeyRejected -> SaveAiKeyResult.Rejected
            GeminiApi.Reply.Offline -> SaveAiKeyResult.Offline
            is GeminiApi.Reply.Failed -> SaveAiKeyResult.Failed(reply.status)
        }
    }

    override suspend fun remove() = lock.withLock {
        withContext(io) { vault.clear() }
        key.value = null
        loaded = true
    }

    private fun saved(key: String) = SavedAiKey(key.takeLast(4))
}
