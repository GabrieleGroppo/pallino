package com.gabriele.pallino.data.ai.remote

import com.gabriele.pallino.data.ai.AiEngine
import com.gabriele.pallino.data.ai.AiExtraction
import com.gabriele.pallino.data.ai.LocalModel
import com.gabriele.pallino.data.ai.TaskExtractionProtocol
import com.gabriele.pallino.data.ai.local.AiKeyVault
import com.gabriele.pallino.data.remote.HttpRequest
import com.gabriele.pallino.data.remote.HttpResponse
import com.gabriele.pallino.data.remote.HttpTransport
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Robolectric for org.json. Google answers as recorded in its API reference. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GeminiAiProviderTest {
    class Vault(var key: String? = "AIzaTestKey0042") : AiKeyVault {
        override fun load() = key
        override fun save(key: String) { this.key = key }
        override fun clear() { key = null }
    }

    private class Google(val answer: (HttpRequest) -> HttpResponse) : HttpTransport {
        val requests = mutableListOf<HttpRequest>()
        override fun send(request: HttpRequest): HttpResponse { requests += request; return answer(request) }
    }

    private val today = LocalDate.of(2026, 11, 2)
    private val zone = ZoneId.of("Europe/Rome")
    private val note = "Spesa\nDevo chiamare Luca domani. Ho già inviato il report."
    private val tasks = """{"version":1,"tasks":[{"title":"Chiamare Luca","day":"2026-11-03","deadline":null,"parent":null,"evidence":"Devo chiamare Luca domani"}]}"""

    private fun candidate(vararg parts: JSONObject, finish: String = "STOP") = HttpResponse(200, JSONObject().put("candidates", JSONArray().put(
        JSONObject().put("content", JSONObject().put("role", "model").put("parts", JSONArray(parts.toList()))).put("finishReason", finish),
    )).toString())

    private fun text(text: String, thought: Boolean = false) = JSONObject().put("text", text).apply { if (thought) put("thought", true) }

    private fun provider(google: Google, vault: AiKeyVault = Vault()) = GeminiAiProvider(vault, GeminiApi(google, Dispatchers.Unconfined), Dispatchers.Unconfined)

    @Test fun sendsTheNoteAsDataWithTheKeyInAHeaderAndChecksTheAnswer() = runTest {
        val google = Google { candidate(text("thinking about it", thought = true), text(tasks)) }
        val result = provider(google).extractTasks(AiEngine.Cloud, note, today, zone)
        assertEquals("Chiamare Luca", (result as AiExtraction.Success).tasks.single().title)
        assertEquals(LocalDate.of(2026, 11, 3), result.tasks.single().day)
        val request = google.requests.single()
        assertEquals("POST", request.method)
        assertEquals("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent", request.url)
        assertEquals("AIzaTestKey0042", request.headers["x-goog-api-key"])
        assertFalse(request.url.contains("AIza"))
        val body = JSONObject(request.body!!)
        val system = body.getJSONObject("systemInstruction").getJSONArray("parts").getJSONObject(0).getString("text")
        assertEquals(TaskExtractionProtocol.SYSTEM, system)
        assertFalse(system.contains("Luca"))
        val input = body.getJSONArray("contents").getJSONObject(0)
        assertEquals("user", input.getString("role"))
        assertEquals(TaskExtractionProtocol.input(note, today, zone), input.getJSONArray("parts").getJSONObject(0).getString("text"))
        val config = body.getJSONObject("generationConfig")
        assertEquals("application/json", config.getString("responseMimeType"))
        assertEquals(TaskExtractionProtocol.responseSchema().toString(), config.getJSONObject("responseJsonSchema").toString())
        assertEquals("MEDIUM", config.getJSONObject("thinkingConfig").getString("thinkingLevel"))
        assertFalse(config.has("temperature"))
    }

    @Test fun anAnswerCutShortBlockedOrOutsideTheProtocolIsInvalid() = runTest {
        val answers = listOf(
            candidate(text(tasks), finish = "MAX_TOKENS"),
            candidate(text(tasks), finish = "SAFETY"),
            HttpResponse(200, """{"promptFeedback":{"blockReason":"SAFETY"}}"""),
            candidate(text(tasks.replace("Devo chiamare Luca domani", "Invented quote"))),
            candidate(text("Sure! Here are your tasks.")),
        )
        answers.forEach { answer ->
            assertEquals(answer.body, AiExtraction.InvalidResponse, provider(Google { answer }).extractTasks(AiEngine.Cloud, note, today, zone))
        }
    }

    @Test fun googleErrorsBecomeWhatTheUserCanDoAboutThem() = runTest {
        val invalidKey = """{"error":{"code":400,"message":"API key not valid. Please pass a valid API key.","status":"INVALID_ARGUMENT","details":[{"@type":"type.googleapis.com/google.rpc.ErrorInfo","reason":"API_KEY_INVALID"}]}}"""
        val cases = mapOf(
            HttpResponse(400, invalidKey) to AiExtraction.KeyRejected,
            HttpResponse(403, """{"error":{"code":403,"status":"PERMISSION_DENIED"}}""") to AiExtraction.KeyRejected,
            HttpResponse(429, """{"error":{"code":429,"status":"RESOURCE_EXHAUSTED"}}""") to AiExtraction.RateLimited,
            HttpResponse(400, """{"error":{"code":400,"status":"INVALID_ARGUMENT"}}""") to AiExtraction.Failed,
            HttpResponse(503, """{"error":{"code":503,"status":"UNAVAILABLE"}}""") to AiExtraction.Failed,
            // not even an answer of the API's: something between the phone and Google
            HttpResponse(200, "<html>captive portal</html>") to AiExtraction.Failed,
        )
        cases.forEach { (answer, expected) -> assertEquals(answer.body, expected, provider(Google { answer }).extractTasks(AiEngine.Cloud, note, today, zone)) }
        assertEquals(AiExtraction.Offline, provider(Google { throw IOException("no route") }).extractTasks(AiEngine.Cloud, note, today, zone))
    }

    @Test fun nothingLeavesThePhoneWithoutAKeyForATooLongNoteOrForAnotherEngine() = runTest {
        val google = Google { candidate(text(tasks)) }
        assertEquals(AiExtraction.KeyMissing, provider(google, Vault(key = null)).extractTasks(AiEngine.Cloud, note, today, zone))
        assertEquals(
            AiExtraction.InputTooLong(GeminiAiProvider.MAX_INPUT_BYTES),
            provider(google).extractTasks(AiEngine.Cloud, "è".repeat(GeminiAiProvider.MAX_INPUT_BYTES / 2 + 1), today, zone),
        )
        assertEquals(AiExtraction.Unavailable, provider(google).extractTasks(AiEngine.OnDevice(LocalModel.Qwen3Small), note, today, zone))
        assertTrue(google.requests.isEmpty())
    }
}
