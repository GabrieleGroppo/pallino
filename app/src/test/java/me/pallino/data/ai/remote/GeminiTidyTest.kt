package me.pallino.data.ai.remote

import me.pallino.data.ai.AiEngine
import me.pallino.data.ai.CloudAi
import me.pallino.data.ai.NoteTidy
import me.pallino.data.ai.AiTidy
import me.pallino.data.ai.LocalModel
import me.pallino.data.ai.TaskTidyProtocol
import me.pallino.data.ai.TaskTidyRequest
import me.pallino.data.ai.TaskReading
import me.pallino.data.remote.HttpRequest
import me.pallino.data.remote.HttpResponse
import me.pallino.data.remote.HttpTransport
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

/** Tidy in the cloud: the task as data, the key in a header, the answer checked as on the phone. Robolectric for org.json. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GeminiTidyTest {
    private class Google(val answer: (HttpRequest) -> HttpResponse) : HttpTransport {
        val requests = mutableListOf<HttpRequest>()
        override fun send(request: HttpRequest): HttpResponse { requests += request; return answer(request) }
    }

    private val tomorrow = LocalDate.of(2026, 12, 11)
    private val task = TaskTidyRequest(
        "devo ritirare il pane domani alle 7", TaskReading("Devo ritirare il pane", day = tomorrow, time = LocalTime.of(7, 0)),
        LocalDate.of(2026, 12, 10).atTime(10, 49), ZoneId.of("Europe/Rome"),
    )
    private val reading = """{"version":2,"title":"Ritira il pane","day":"2026-12-11","time":"07:00","deadline":null,"deadlineTime":null,"priority":null,"location":null,"space":null,"project":null}"""

    private fun candidate(text: String, finish: String = "STOP") = HttpResponse(200, JSONObject().put("candidates", JSONArray().put(
        JSONObject().put("content", JSONObject().put("role", "model").put("parts", JSONArray().put(JSONObject().put("text", text)))).put("finishReason", finish),
    )).toString())

    private fun provider(google: Google, key: String? = "AIzaTestKey0042") =
        CloudAiProvider(CloudAi.Google, GeminiAiProviderTest.Vault(key), GeminiApi(google, Dispatchers.Unconfined), Dispatchers.Unconfined)

    @Test fun sendsTheTaskAsDataWithTheKeyInAHeaderAndChecksTheAnswer() = runTest {
        val google = Google { candidate(reading) }
        val result = provider(google).tidyTask(AiEngine.Cloud(CloudAi.Google), task)
        assertEquals(AiTidy.Success(TaskReading("Ritira il pane", day = tomorrow, time = LocalTime.of(7, 0))), result)
        val request = google.requests.single()
        assertEquals("AIzaTestKey0042", request.headers["x-goog-api-key"])
        assertFalse(request.url.contains("AIza"))
        val body = JSONObject(request.body!!)
        val system = body.getJSONObject("systemInstruction").getJSONArray("parts").getJSONObject(0).getString("text")
        assertEquals(TaskTidyProtocol.SYSTEM, system)
        assertEquals(TaskTidyProtocol.input(task), body.getJSONArray("contents").getJSONObject(0).getJSONArray("parts").getJSONObject(0).getString("text"))
        val config = body.getJSONObject("generationConfig")
        assertEquals("application/json", config.getString("responseMimeType"))
        // one task, wanted while Add is open
        assertEquals("LOW", config.getJSONObject("thinkingConfig").getString("thinkingLevel"))
        assertEquals(CloudAiProvider.MAX_TIDY_OUTPUT_TOKENS, config.getInt("maxOutputTokens"))
    }

    @Test fun aNoteGoesAsItIsAndComesBackLaidOut() = runTest {
        val google = Google { candidate("""{"version":1,"markdown":"# Title\n\n- one"}""") }
        val cloud = AiEngine.Cloud(CloudAi.Google)
        assertEquals(NoteTidy.Success("# Title\n\n- one"), provider(google).tidyNote(cloud, "#Title\n* one"))
        val body = JSONObject(google.requests.single().body!!)
        assertEquals("#Title\n* one", body.getJSONArray("contents").getJSONObject(0).getJSONArray("parts").getJSONObject(0).getString("text"))
        assertEquals(12 + 2_048, body.getJSONObject("generationConfig").getInt("maxOutputTokens"))
        assertEquals(NoteTidy.InvalidResponse, provider(Google { candidate("{}", finish = "MAX_TOKENS") }).tidyNote(cloud, "a"))
        assertEquals(NoteTidy.KeyMissing, provider(google, key = null).tidyNote(cloud, "a"))
    }

    @Test fun anAnswerCutShortOrOutsideTheProtocolIsInvalid() = runTest {
        listOf(
            candidate(reading, finish = "MAX_TOKENS"),
            candidate(reading.replace("Ritira il pane", "Call the notary")),
            candidate("Sure! Here it is."),
        ).forEach { answer -> assertEquals(answer.body, AiTidy.InvalidResponse, provider(Google { answer }).tidyTask(AiEngine.Cloud(CloudAi.Google), task)) }
    }

    @Test fun googleErrorsBecomeWhatTheUserCanDoAboutThem() = runTest {
        val cases = mapOf(
            HttpResponse(403, """{"error":{"code":403,"status":"PERMISSION_DENIED"}}""") to AiTidy.KeyRejected,
            HttpResponse(429, """{"error":{"code":429,"status":"RESOURCE_EXHAUSTED"}}""") to AiTidy.RateLimited,
            HttpResponse(503, """{"error":{"code":503,"status":"UNAVAILABLE"}}""") to AiTidy.Failed,
        )
        cases.forEach { (answer, expected) -> assertEquals(answer.body, expected, provider(Google { answer }).tidyTask(AiEngine.Cloud(CloudAi.Google), task)) }
        assertEquals(AiTidy.Offline, provider(Google { throw IOException("no route") }).tidyTask(AiEngine.Cloud(CloudAi.Google), task))
    }

    @Test fun nothingLeavesThePhoneWithoutAKeyForATooLongTaskOrForAnotherEngine() = runTest {
        val google = Google { candidate(reading) }
        assertEquals(AiTidy.KeyMissing, provider(google, key = null).tidyTask(AiEngine.Cloud(CloudAi.Google), task))
        assertEquals(
            AiTidy.InputTooLong(TaskTidyProtocol.MAX_INPUT_BYTES),
            provider(google).tidyTask(AiEngine.Cloud(CloudAi.Google), task.copy(written = "è".repeat(TaskTidyProtocol.MAX_INPUT_BYTES / 2 + 1))),
        )
        assertEquals(AiTidy.Unavailable, provider(google).tidyTask(AiEngine.OnDevice(LocalModel.Qwen3Small), task))
        assertTrue(google.requests.isEmpty())
    }
}
