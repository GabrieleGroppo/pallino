package me.pallino.data.ai.remote

import me.pallino.data.ai.AiEngine
import me.pallino.data.ai.AiExtraction
import me.pallino.data.ai.AiProvider
import me.pallino.data.ai.AiTidy
import me.pallino.data.ai.CloudAi
import me.pallino.data.ai.NoteTidy
import me.pallino.data.ai.NoteTidyProtocol
import me.pallino.data.ai.PhotoReading
import me.pallino.data.ai.PhotoTextProtocol
import me.pallino.data.ai.TaskExtractionProtocol
import me.pallino.data.ai.TaskExtractionRequest
import me.pallino.data.ai.TaskTidyProtocol
import me.pallino.data.ai.TaskTidyRequest
import me.pallino.data.ai.local.AiKeyVault
import me.pallino.data.ai.remote.CloudAiApi.Reply
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * [AiEngine.Cloud] on [service]: the steps the user delegated, with their own key. Tasks come with every field Pallino
 * keeps ([TaskExtractionProtocol.Full]), the answer checked like the phone's. A photo goes as a JPEG made by [photos]
 * (reduced, without what its camera wrote in it), and its text comes back as Markdown. A task written on Add is tidied
 * with [TaskTidyProtocol], checked as on the phone; a note's Markdown with [NoteTidyProtocol]. What each service wants is in its [CloudAiApi].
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
        val question = AiQuestion(TaskExtractionProtocol.Full.SYSTEM, TaskExtractionProtocol.Full.input(request), MAX_OUTPUT_TOKENS, careful = true)
        return when (val reply = api.ask(key, question)) {
            is Reply.Ok -> reply.text
                ?.let { runCatching { AiExtraction.Success(TaskExtractionProtocol.Full.parse(it, request)) }.getOrNull() }
                ?: AiExtraction.InvalidResponse
            Reply.KeyRejected -> AiExtraction.KeyRejected
            Reply.NoCredit -> AiExtraction.NoCredit
            Reply.RateLimited -> AiExtraction.RateLimited
            Reply.Offline -> AiExtraction.Offline
            is Reply.Failed -> AiExtraction.Failed
        }
    }

    override suspend fun tidyTask(engine: AiEngine, request: TaskTidyRequest): AiTidy {
        if (engine != AiEngine.Cloud(service)) return AiTidy.Unavailable
        if (request.written.toByteArray(Charsets.UTF_8).size > TaskTidyProtocol.MAX_INPUT_BYTES) {
            return AiTidy.InputTooLong(TaskTidyProtocol.MAX_INPUT_BYTES)
        }
        val key = key() ?: return AiTidy.KeyMissing
        // one task: little to think about, and the answer is wanted while Add is still open
        val question = AiQuestion(TaskTidyProtocol.SYSTEM, TaskTidyProtocol.input(request), MAX_TIDY_OUTPUT_TOKENS)
        return when (val reply = api.ask(key, question)) {
            is Reply.Ok -> reply.text
                ?.let { runCatching { AiTidy.Success(TaskTidyProtocol.parse(it, request)) }.getOrNull() }
                ?: AiTidy.InvalidResponse
            Reply.KeyRejected -> AiTidy.KeyRejected
            Reply.NoCredit -> AiTidy.NoCredit
            Reply.RateLimited -> AiTidy.RateLimited
            Reply.Offline -> AiTidy.Offline
            is Reply.Failed -> AiTidy.Failed
        }
    }

    override suspend fun tidyNote(engine: AiEngine, text: String): NoteTidy {
        if (engine != AiEngine.Cloud(service)) return NoteTidy.Unavailable
        val key = key() ?: return NoteTidy.KeyMissing
        val bytes = text.toByteArray(Charsets.UTF_8).size
        if (bytes > NoteTidyProtocol.MAX_INPUT_BYTES) return NoteTidy.InputTooLong(NoteTidyProtocol.MAX_INPUT_BYTES)
        val question = AiQuestion(NoteTidyProtocol.SYSTEM, text, NoteTidyProtocol.outputTokens(bytes), note = true)
        return when (val reply = api.ask(key, question)) {
            is Reply.Ok -> reply.text?.let(NoteTidyProtocol::read)?.let { NoteTidy.Success(it) } ?: NoteTidy.InvalidResponse
            Reply.KeyRejected -> NoteTidy.KeyRejected
            Reply.NoCredit -> NoteTidy.NoCredit
            Reply.RateLimited -> NoteTidy.RateLimited
            Reply.Offline -> NoteTidy.Offline
            is Reply.Failed -> NoteTidy.Failed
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
        /** Far more than the phone takes, still a bounded request on the user's quota. */
        const val MAX_INPUT_BYTES = 60_000
        /** 30 tasks with every field, and the thinking, which counts too. */
        const val MAX_OUTPUT_TOKENS = 16_384
        /** One task's reading, and a little thinking. */
        const val MAX_TIDY_OUTPUT_TOKENS = 2_048
        /** A dense page of text, and the thinking. */
        const val MAX_PHOTO_OUTPUT_TOKENS = 8_192
        /** A JPEG of 2048 px is far less; past this a photo isn't sent. */
        const val MAX_PHOTO_BYTES = 6 * 1024 * 1024
    }
}
