package me.pallino.data.ai.remote

/** What is asked of a model in the cloud, whichever service it runs on. */
internal class AiQuestion(
    /** What the model is told to do: never holds anything the user wrote. */
    val system: String,
    /** What it works on: the note, the task, or the request about [jpeg]. */
    val input: String,
    /** The longest answer, with the model's thinking where that counts too. */
    val maxTokens: Int,
    /** The answer is JSON; else plain text. */
    val json: Boolean = true,
    /** Worth more thinking than the least, where the service lets it be chosen. */
    val careful: Boolean = false,
    /** A picture to read, as a JPEG. */
    val jpeg: ByteArray? = null,
    /** A whole note to lay out: an answer as long as the note, for which a service may have models of its own. */
    val note: Boolean = false,
)

/** The API of one [me.pallino.data.ai.CloudAi], with the user's key: its addresses, its format and its errors. */
internal interface CloudAiApi {
    /** What an exchange came to. */
    sealed interface Reply {
        /** What the model wrote; null when it didn't finish by itself (cut short, blocked) or gave no answer. */
        data class Ok(val text: String?) : Reply
        data object KeyRejected : Reply
        /** The key is good, its account isn't paid for (402): only a question gets it, not [checkKey]. */
        data object NoCredit : Reply
        data object RateLimited : Reply
        data object Offline : Reply
        data class Failed(val status: Int) : Reply
    }

    /** The model's description: answers only to a key that may use it. Carries nothing of the user's. */
    suspend fun checkKey(key: String): Reply

    suspend fun ask(key: String, question: AiQuestion): Reply
}
