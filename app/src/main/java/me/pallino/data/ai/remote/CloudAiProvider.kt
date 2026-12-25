package me.pallino.data.ai.remote

import me.pallino.data.ai.AiEngine
import me.pallino.data.ai.AiExtraction
import me.pallino.data.ai.AiProvider
import me.pallino.data.ai.CloudAi
import me.pallino.data.ai.PhotoReading
import me.pallino.data.ai.PhotoTextProtocol
import me.pallino.data.ai.RamblerProtocol
import me.pallino.data.ai.TaskExtractionProtocol
import me.pallino.data.ai.TaskExtractionRequest
import me.pallino.data.ai.local.AiKeyVault
import me.pallino.data.ai.remote.CloudAiApi.Reply
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * [AiEngine.Cloud] on [service]: the steps the user delegated, with their own key. Tasks come with every field Pallino
 * keeps, the answer checked ([TaskExtractionProtocol], or [RamblerProtocol] for what was dictated). A photo goes as a JPEG made by [photos]
 * (reduced, without what its camera wrote in it), and its text comes back as Markdown.
 * What each service wants is in its [CloudAiApi].
 */
class CloudAiProvider internal constructor(
    private val service: CloudAi,
    private val vault: AiKeyVault,
    private val api: CloudAiApi,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    /** The photo at a uri as JPEG bytes, or null when it can't be read; none: photos aren't read. */
    private val photos: (suspend (String) -> ByteArray?)? = null,
) : AiProvider {
    override suspend fun extractTasks(engine: AiEngine, request: TaskExtractionRequest): AiExtraction {
        if (engine != AiEngine.Cloud(service)) return AiExtraction.Unavailable
        if (request.text.toByteArray(Charsets.UTF_8).size > MAX_INPUT_BYTES) return AiExtraction.InputTooLong(MAX_INPUT_BYTES)
        val key = key() ?: return AiExtraction.KeyMissing
        val dictated = request.spaces != null
        // who speaks sees the tasks come, and all of it is read again at the next pause: soon is better than at length
        val question = if (dictated) AiQuestion(RamblerProtocol.SYSTEM, RamblerProtocol.input(request), MAX_OUTPUT_TOKENS)
        else AiQuestion(TaskExtractionProtocol.SYSTEM, TaskExtractionProtocol.input(request), MAX_OUTPUT_TOKENS, careful = true)
        return when (val reply = api.ask(key, question)) {
            is Reply.Ok -> reply.text
                ?.let { runCatching { AiExtraction.Success(if (dictated) RamblerProtocol.parse(it, request) else TaskExtractionProtocol.parse(it, request)) }.getOrNull() }
                ?: AiExtraction.InvalidResponse
            Reply.KeyRejected -> AiExtraction.KeyRejected
            Reply.NoCredit -> AiExtraction.NoCredit
            Reply.RateLimited -> AiExtraction.RateLimited
            Reply.Offline -> AiExtraction.Offline
            is Reply.Failed -> AiExtraction.Failed
        }
    }

    override suspend fun readPhoto(engine: AiEngine, photo: String): PhotoReading {
        if (engine != AiEngine.Cloud(service)) return PhotoReading.Unavailable
        val jpeg = photos ?: return PhotoReading.Unavailable
        val key = key() ?: return PhotoReading.KeyMissing
        val bytes = jpeg(photo) ?: return PhotoReading.Unreadable
        if (bytes.size > MAX_PHOTO_BYTES) return PhotoReading.Unreadable
        // copying what is written needs little thought, and a page of handwriting some
        val question = AiQuestion(PhotoTextProtocol.SYSTEM, PhotoTextProtocol.PROMPT, MAX_PHOTO_OUTPUT_TOKENS, json = false, jpeg = bytes)
        return when (val reply = api.ask(key, question)) {
            is Reply.Ok -> when (val answer = reply.text) {
                null -> PhotoReading.Failed
                // an answer that ended on its own: its text, or none
                else -> PhotoTextProtocol.read(answer)?.let { PhotoReading.Read(it) } ?: PhotoReading.NoText
            }
            Reply.KeyRejected -> PhotoReading.KeyRejected
            Reply.NoCredit -> PhotoReading.NoCredit
            Reply.RateLimited -> PhotoReading.RateLimited
            Reply.Offline -> PhotoReading.Offline
            is Reply.Failed -> PhotoReading.Failed
        }
    }

    private suspend fun key(): String? = withContext(io) { vault.load() }

    internal companion object {
        /** Far more than a note usually has, still a bounded request on the user's quota. */
        const val MAX_INPUT_BYTES = 60_000
        /** 30 tasks with every field, and the thinking, which counts too. */
        const val MAX_OUTPUT_TOKENS = 16_384
        /** A dense page of text, and the thinking. */
        const val MAX_PHOTO_OUTPUT_TOKENS = 8_192
        /** A JPEG of 2048 px is far less; past this a photo isn't sent. */
        const val MAX_PHOTO_BYTES = 6 * 1024 * 1024
    }
}
