package me.pallino.data.ai.remote

import me.pallino.data.remote.HttpTransport
import me.pallino.logic.ai.MistralChat
import java.util.Base64
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/** The API of Mistral AI, with the user's key: its format is [MistralChat], the same on Pallino Web. */
internal class MistralApi(transport: HttpTransport, io: CoroutineDispatcher = Dispatchers.IO) : CloudAiApi {
    private val http = AiHttp(transport, io)

    override suspend fun checkKey(key: String) =
        http.send(MistralChat.KEY_CHECK, MistralChat.authorization(key), read = MistralChat::answer)

    /** [AiQuestion.careful] has no middle here: the model thinks at length or not at all. */
    override suspend fun ask(key: String, question: AiQuestion) = http.send(
        MistralChat.QUESTIONS, MistralChat.authorization(key),
        with(question) { MistralChat.question(system, input, maxTokens, json, jpeg?.let(Base64.getEncoder()::encodeToString)) },
        read = MistralChat::answer,
    )
}
