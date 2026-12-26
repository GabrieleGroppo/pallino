package me.pallino.logic.ai

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull

/** What Mistral is asked, and what each of its answers becomes: its answers as in its API reference. */
class MistralChatTest {
    private fun choice(content: String, finish: String? = "\"stop\"") =
        """{"object":"chat.completion","choices":[{"index":0,"message":{"role":"assistant","content":$content}${finish?.let { ""","finish_reason":$it""" } ?: ""}}]}"""

    @Test fun theQuestionIsDataApartFromTheInstructions() {
        val body = MistralChat.question("Answer in JSON.", "Ritira \"il pane\"\nalle 7", 2048)
        assertEquals(
            mapOf(
                "model" to "mistral-small-2603",
                "messages" to listOf(
                    mapOf("role" to "system", "content" to "Answer in JSON."),
                    mapOf("role" to "user", "content" to "Ritira \"il pane\"\nalle 7"),
                ),
                "max_tokens" to 2048.0, "temperature" to 0.0, "reasoning_effort" to "none", "response_format" to mapOf("type" to "json_object"),
            ),
            Json.read(body),
        )
        assertEquals("https://api.mistral.ai/v1/chat/completions", MistralChat.QUESTIONS)
        assertEquals("https://api.mistral.ai/v1/models/mistral-small-2603", MistralChat.KEY_CHECK)
        assertEquals("Authorization" to "Bearer key42", MistralChat.authorization("key42"))
        assertFalse("key42" in MistralChat.KEY_CHECK)
    }

    @Test fun aPictureGoesBeforeWhatIsAskedOfIt() {
        val body = Json.read(MistralChat.question("Read.", "What is written?", 10, json = false, jpeg = "/9g=")) as Map<*, *>
        assertEquals(mapOf("type" to "text"), body["response_format"])
        assertEquals(
            listOf(mapOf("type" to "image_url", "image_url" to "data:image/jpeg;base64,/9g="), mapOf("type" to "text", "text" to "What is written?")),
            ((body["messages"] as List<*>)[1] as Map<*, *>)["content"],
        )
    }

    @Test fun theAnswerIsTheTextOfTheFirstChoice() {
        assertEquals("{\"a\": 1}", MistralChat.answer(choice("\"{\\\"a\\\": 1}\"")))
        assertEquals("ok", MistralChat.answer(choice("\"ok\"", finish = null)))
        assertEquals("", MistralChat.answer(choice("null")))
        val chunks = """[{"type":"thinking","thinking":[{"type":"text","text":"Luca, tomorrow"}]},{"type":"text","text":"on"},{"type":"text","text":"e"}]"""
        assertEquals("one", MistralChat.answer(choice(chunks)))
    }

    @Test fun anAnswerCutShortIsNone() {
        assertNull(MistralChat.answer(choice("\"half\"", finish = "\"length\"")))
        assertNull(MistralChat.answer(choice("\"half\"", finish = "null")))
        assertNull(MistralChat.answer("""{"object":"chat.completion","choices":[]}"""))
        assertNull(MistralChat.answer("{}"))
        listOf("<html>captive portal</html>", "", "[]", "null").forEach { assertFailsWith<IllegalArgumentException>(it) { MistralChat.answer(it) } }
    }

    @Test fun theStatusSaysWhatTheUserCanDo() {
        val cases = mapOf(
            200 to AiStatus.Ok, 299 to AiStatus.Ok, 401 to AiStatus.KeyRejected, 403 to AiStatus.KeyRejected, 402 to AiStatus.NoCredit,
            429 to AiStatus.RateLimited, 400 to AiStatus.Failed, 422 to AiStatus.Failed, 503 to AiStatus.Failed, 304 to AiStatus.Failed,
        )
        cases.forEach { (status, meaning) -> assertEquals(meaning, AiStatus.of(status), "$status") }
    }
}
