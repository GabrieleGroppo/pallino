package com.gabriele.pallino.data.ai.remote

import com.gabriele.pallino.data.ai.AiEngine
import com.gabriele.pallino.data.ai.AiPrettify
import com.gabriele.pallino.data.ai.LocalModel
import com.gabriele.pallino.data.ai.TaskPrettifyProtocol
import com.gabriele.pallino.data.ai.TaskPrettifyRequest
import com.gabriele.pallino.data.ai.TaskReading
import com.gabriele.pallino.data.remote.HttpRequest
import com.gabriele.pallino.data.remote.HttpResponse
import com.gabriele.pallino.data.remote.HttpTransport
import java.io.IOException
import java.time.LocalDate
import java.time.LocalTime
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

/** Prettify in the cloud: the task as data, the key in a header, the answer checked as on the phone. Robolectric for org.json. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GeminiPrettifyTest {
    private class Google(val answer: (HttpRequest) -> HttpResponse) : HttpTransport {
        val requests = mutableListOf<HttpRequest>()
        override fun send(request: HttpRequest): HttpResponse { requests += request; return answer(request) }
    }

    private val tomorrow = LocalDate.of(2026, 12, 11)
    private val task = TaskPrettifyRequest(
        "devo ritirare il pane domani alle 7", TaskReading("Devo ritirare il pane", day = tomorrow, time = LocalTime.of(7, 0)),
        LocalDate.of(2026, 12, 10).atTime(10, 49), ZoneId.of("Europe/Rome"),
    )
    private val reading = """{"version":2,"title":"Ritira il pane","day":"2026-12-11","time":"07:00","deadline":null,"deadlineTime":null,"priority":null,"location":null,"space":null,"project":null}"""

    private fun candidate(text: String, finish: String = "STOP") = HttpResponse(200, JSONObject().put("candidates", JSONArray().put(
        JSONObject().put("content", JSONObject().put("role", "model").put("parts", JSONArray().put(JSONObject().put("text", text)))).put("finishReason", finish),
    )).toString())

    private fun provider(google: Google, key: String? = "AIzaTestKey0042") =
        GeminiAiProvider(GeminiAiProviderTest.Vault(key), GeminiApi(google, Dispatchers.Unconfined), Dispatchers.Unconfined)

    @Test fun sendsTheTaskAsDataWithTheKeyInAHeaderAndChecksTheAnswer() = runTest {
        val google = Google { candidate(reading) }
        val result = provider(google).prettifyTask(AiEngine.Cloud, task)
        assertEquals(AiPrettify.Success(TaskReading("Ritira il pane", day = tomorrow, time = LocalTime.of(7, 0))), result)
        val request = google.requests.single()
        assertEquals("AIzaTestKey0042", request.headers["x-goog-api-key"])
        assertFalse(request.url.contains("AIza"))
        val body = JSONObject(request.body!!)
        val system = body.getJSONObject("systemInstruction").getJSONArray("parts").getJSONObject(0).getString("text")
        assertEquals(TaskPrettifyProtocol.SYSTEM, system)
        assertEquals(TaskPrettifyProtocol.input(task), body.getJSONArray("contents").getJSONObject(0).getJSONArray("parts").getJSONObject(0).getString("text"))
        val config = body.getJSONObject("generationConfig")
        assertEquals("application/json", config.getString("responseMimeType"))
        // one task, wanted while Add is open
        assertEquals("LOW", config.getJSONObject("thinkingConfig").getString("thinkingLevel"))
        assertEquals(GeminiAiProvider.MAX_PRETTIFY_OUTPUT_TOKENS, config.getInt("maxOutputTokens"))
    }

    @Test fun anAnswerCutShortOrOutsideTheProtocolIsInvalid() = runTest {
        listOf(
            candidate(reading, finish = "MAX_TOKENS"),
            candidate(reading.replace("Ritira il pane", "Call the notary")),
            candidate("Sure! Here it is."),
        ).forEach { answer -> assertEquals(answer.body, AiPrettify.InvalidResponse, provider(Google { answer }).prettifyTask(AiEngine.Cloud, task)) }
    }

    @Test fun googleErrorsBecomeWhatTheUserCanDoAboutThem() = runTest {
        val cases = mapOf(
            HttpResponse(403, """{"error":{"code":403,"status":"PERMISSION_DENIED"}}""") to AiPrettify.KeyRejected,
            HttpResponse(429, """{"error":{"code":429,"status":"RESOURCE_EXHAUSTED"}}""") to AiPrettify.RateLimited,
            HttpResponse(503, """{"error":{"code":503,"status":"UNAVAILABLE"}}""") to AiPrettify.Failed,
        )
        cases.forEach { (answer, expected) -> assertEquals(answer.body, expected, provider(Google { answer }).prettifyTask(AiEngine.Cloud, task)) }
        assertEquals(AiPrettify.Offline, provider(Google { throw IOException("no route") }).prettifyTask(AiEngine.Cloud, task))
    }

    @Test fun nothingLeavesThePhoneWithoutAKeyForATooLongTaskOrForAnotherEngine() = runTest {
        val google = Google { candidate(reading) }
        assertEquals(AiPrettify.KeyMissing, provider(google, key = null).prettifyTask(AiEngine.Cloud, task))
        assertEquals(
            AiPrettify.InputTooLong(TaskPrettifyProtocol.MAX_INPUT_BYTES),
            provider(google).prettifyTask(AiEngine.Cloud, task.copy(written = "è".repeat(TaskPrettifyProtocol.MAX_INPUT_BYTES / 2 + 1))),
        )
        assertEquals(AiPrettify.Unavailable, provider(google).prettifyTask(AiEngine.OnDevice(LocalModel.Qwen3Small), task))
        assertTrue(google.requests.isEmpty())
    }
}
