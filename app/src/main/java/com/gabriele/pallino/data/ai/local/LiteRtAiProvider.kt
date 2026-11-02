package com.gabriele.pallino.data.ai.local

import android.os.Build

import com.gabriele.pallino.data.ai.AiEngine
import com.gabriele.pallino.data.ai.AiExtraction
import com.gabriele.pallino.data.ai.AiProvider
import com.gabriele.pallino.data.ai.TaskExtractionProtocol
import com.gabriele.pallino.data.ai.TaskExtractionRequest
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import com.google.ai.edge.litertlm.SamplerConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * [AiEngine.OnDevice]: one short-lived engine at a time; the lease also prevents removal during inference. Small
 * models get the short protocol (version 1: title, dates, subtasks).
 */
class LiteRtAiProvider(
    private val models: FileLocalModelRepository,
    private val worker: CoroutineDispatcher = Dispatchers.IO,
    // The emulator's Vulkan translator can abort the host process rather than return an SDK error.
    // Physical devices try GPU first; CPU is also the fallback for recoverable GPU initialization errors.
    private val preferGpu: Boolean = Build.HARDWARE !in setOf("ranchu", "goldfish"),
) : AiProvider {
    override suspend fun extractTasks(engine: AiEngine, request: TaskExtractionRequest): AiExtraction = withContext(worker) {
        val model = (engine as? AiEngine.OnDevice)?.model ?: return@withContext AiExtraction.Unavailable
        val text = request.text
        if (text.toByteArray(Charsets.UTF_8).size > TaskExtractionProtocol.MAX_INPUT_BYTES) {
            return@withContext AiExtraction.InputTooLong(TaskExtractionProtocol.MAX_INPUT_BYTES)
        }
        val input = TaskExtractionProtocol.input(text, request.now.toLocalDate(), request.zone)
        // A UTF-8 byte upper bound covers byte fallback tokenization without allocating the entire
        // supported context for a short note. Reserve output and chat-template tokens explicitly.
        val contextTokens = input.toByteArray(Charsets.UTF_8).size + TaskExtractionProtocol.SYSTEM.toByteArray(Charsets.UTF_8).size + 2048 + 512
        models.lease.withLock {
            val file = models.file(model)
            if (!file.isFile || file.length() != model.artifact().bytes) return@withLock AiExtraction.ModelMissing
            try {
                val engine = if (!preferGpu) initialize(file.path, Backend.CPU(), contextTokens) else try { initialize(file.path, Backend.GPU(), contextTokens) } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    currentCoroutineContext().ensureActive()
                    initialize(file.path, Backend.CPU(), contextTokens)
                }
                engine.use {
                    currentCoroutineContext().ensureActive()
                    it.createConversation(ConversationConfig(
                        systemInstruction = Contents.of(TaskExtractionProtocol.SYSTEM),
                        thinkingConfig = ThinkingConfig(enableThinking = false),
                        samplerConfig = SamplerConfig(topK = 1, topP = 1.0, temperature = 0.0),
                    )).use { conversation ->
                        val response = StringBuilder()
                        try {
                            conversation.sendMessageAsync(
                                input, maxOutputToken = 2048,
                                extraContext = mapOf("enable_thinking" to false),
                            ).collect { chunk ->
                                response.append(chunk.toString())
                                check(response.length <= TaskExtractionProtocol.MAX_RESPONSE_CHARS)
                            }
                        } finally {
                            conversation.cancelProcess()
                        }
                        try { AiExtraction.Success(TaskExtractionProtocol.parse(response.toString(), text)) }
                        catch (_: Exception) { AiExtraction.InvalidResponse }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: OutOfMemoryError) {
                AiExtraction.Unavailable
            } catch (_: LinkageError) {
                AiExtraction.Unavailable
            } catch (_: Exception) {
                AiExtraction.Failed
            }
        }
    }

    private fun initialize(path: String, backend: Backend, contextTokens: Int): Engine {
        val engine = Engine(EngineConfig(modelPath = path, backend = backend, maxNumTokens = contextTokens, cacheDir = ":nocache"))
        try { engine.initialize(); return engine } catch (error: Throwable) { if (engine.isInitialized()) engine.close(); throw error }
    }
}
