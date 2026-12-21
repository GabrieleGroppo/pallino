@file:OptIn(ExperimentalJsExport::class)

import me.pallino.logic.ai.AiStatus
import me.pallino.logic.ai.MistralChat

/** Mistral's API for the browser, which makes the exchanges with fetch. */
@JsExport
object MistralAi {
    /** A GET that answers only to a key that may use the model. */
    val keyCheck: String = MistralChat.KEY_CHECK

    /** Where [question] is posted. */
    val questions: String = MistralChat.QUESTIONS

    /** The header with the key: its name and its value. */
    fun authorization(key: String): Array<String> = MistralChat.authorization(key).let { (name, value) -> arrayOf(name, value) }

    /** The body that asks for JSON. */
    fun question(system: String, input: String, maxTokens: Int): String = MistralChat.question(system, input, maxTokens)

    /** What an answer comes to: the name of an [AiStatus], and with Ok its text, if the model finished it by itself. */
    fun read(status: Int, body: String): MistralAnswer {
        val meaning = AiStatus.of(status)
        if (meaning != AiStatus.Ok) return MistralAnswer(meaning.name, null)
        return try {
            MistralAnswer(meaning.name, MistralChat.answer(body))
        } catch (_: IllegalArgumentException) {
            MistralAnswer(AiStatus.Failed.name, null)
        }
    }
}

@JsExport
class MistralAnswer internal constructor(val status: String, val text: String?)
