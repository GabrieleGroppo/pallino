package me.pallino.data.ai.remote

import me.pallino.data.ai.AiEngine
import me.pallino.data.ai.AiExtraction
import me.pallino.data.ai.AiTidy
import me.pallino.data.ai.CloudAi
import me.pallino.data.ai.PhotoReading
import me.pallino.data.ai.PhotoTextProtocol
import me.pallino.data.ai.TaskExtractionProtocol
import me.pallino.data.ai.TaskExtractionRequest
import me.pallino.data.ai.TaskReading
import me.pallino.data.ai.TaskTidyProtocol
import me.pallino.data.ai.TaskTidyRequest
import me.pallino.data.remote.HttpRequest
import me.pallino.data.remote.HttpResponse
import me.pallino.data.remote.HttpTransport
import java.io.IOException
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The steps of AI on Mistral: what is sent, and what each answer becomes. Its answers as in its API reference. Robolectric for org.json. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MistralAiProviderTest {
    private class Mistral(val answer: (HttpRequest) -> HttpResponse) : HttpTransport {
        val requests = mutableListOf<HttpRequest>()
        override fun send(request: HttpRequest): HttpResponse { requests += request; return answer(request) }
    }

    private val mistral = AiEngine.Cloud(CloudAi.Mistral)
    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 1, 2, 3)
    private val note = TaskExtractionRequest(
        "Spesa\nDevo chiamare Luca domani alle 18. Ho già inviato il report.", LocalDate.of(2026, 11, 2).atTime(9, 0), ZoneId.of("Europe/Rome"),
    )
    private val tasks = """{"version":2,"tasks":[{"title":"Chiamare Luca","evidence":"Devo chiamare Luca domani alle 18","description":null,""" +
        """"day":"2026-11-03","time":"18:00","deadline":null,"deadlineTime":null,"priority":null,"tags":[],"assignee":null,""" +
        """"location":null,"reminders":[],"recurrence":null,"parent":null}]}"""
    private val task = TaskTidyRequest(
        "devo ritirare il pane domani alle 7", TaskReading("Devo ritirare il pane", day = LocalDate.of(2026, 12, 11), time = LocalTime.of(7, 0)),
        LocalDate.of(2026, 12, 10).atTime(10, 49), ZoneId.of("Europe/Rome"),
    )

    private fun choice(content: Any, finish: String = "stop") = HttpResponse(200, JSONObject().put("object", "chat.completion").put("choices", JSONArray().put(
        JSONObject().put("index", 0).put("message", JSONObject().put("role", "assistant").put("content", content)).put("finish_reason", finish),
    )).toString())

    private fun provider(service: Mistral, key: String? = "mistralKey0042") =
        CloudAiProvider(CloudAi.Mistral, GeminiAiProviderTest.Vault(key), MistralApi(service, Dispatchers.Unconfined), Dispatchers.Unconfined) { jpeg }

    @Test fun sendsTheNoteAsDataWithTheKeyInAHeaderAndChecksTheAnswer() = runTest {
        val service = Mistral { choice(tasks) }
        val found = (provider(service).extractTasks(mistral, note) as AiExtraction.Success).tasks.single()
        assertEquals("Chiamare Luca", found.title)
        assertEquals(LocalDate.of(2026, 11, 3), found.day)
        assertEquals(LocalTime.of(18, 0), found.time)
        val request = service.requests.single()
        assertEquals("POST", request.method)
        assertEquals("https://api.mistral.ai/v1/chat/completions", request.url)
        assertEquals("Bearer mistralKey0042", request.headers["Authorization"])
        assertFalse(request.body!!.contains("mistralKey"))
        val body = JSONObject(request.body!!)
        assertEquals("mistral-small-2603", body.getString("model"))
        assertEquals("json_object", body.getJSONObject("response_format").getString("type"))
        assertEquals("none", body.getString("reasoning_effort"))
        val messages = body.getJSONArray("messages")
        assertEquals(2, messages.length())
        assertEquals("system", messages.getJSONObject(0).getString("role"))
        assertEquals(TaskExtractionProtocol.Full.SYSTEM, messages.getJSONObject(0).getString("content"))
        assertEquals("user", messages.getJSONObject(1).getString("role"))
        assertEquals(TaskExtractionProtocol.Full.input(note), messages.getJSONObject(1).getString("content"))
        // JSON mode is refused when the prompt doesn't name JSON
        assertTrue(TaskExtractionProtocol.Full.SYSTEM.contains("JSON"))
        assertTrue(TaskTidyProtocol.SYSTEM.contains("JSON"))
    }

    @Test fun anAnswerInChunksIsReadWithoutItsThoughts() = runTest {
        val thinking = JSONObject().put("type", "thinking").put("thinking", JSONArray().put(JSONObject().put("type", "text").put("text", "Luca, tomorrow")))
        val chunks = JSONArray().put(thinking).put(JSONObject().put("type", "text").put("text", tasks))
        assertEquals("Chiamare Luca", (provider(Mistral { choice(chunks) }).extractTasks(mistral, note) as AiExtraction.Success).tasks.single().title)
    }

    @Test fun anAnswerCutShortOrOutsideTheProtocolIsInvalid() = runTest {
        val answers = listOf(
            choice(tasks, finish = "length"), choice("Sure! Here are your tasks."), choice(JSONObject.NULL), choice(""),
            HttpResponse(200, """{"object":"chat.completion","choices":[]}"""),
            choice(tasks.replace("Devo chiamare Luca domani alle 18", "Invented quote")),
        )
        answers.forEach { answer -> assertEquals(answer.body, AiExtraction.InvalidResponse, provider(Mistral { answer }).extractTasks(mistral, note)) }
    }

    @Test fun aTaskIsTidied() = runTest {
        val service = Mistral {
            choice("""{"version":2,"title":"Ritira il pane","day":"2026-12-11","time":"07:00","deadline":null,"deadlineTime":null,"priority":null,"location":null,"space":null,"project":null}""")
        }
        assertEquals("Ritira il pane", (provider(service).tidyTask(mistral, task) as AiTidy.Success).reading.title)
        assertEquals(TaskTidyProtocol.input(task), JSONObject(service.requests.single().body!!).getJSONArray("messages").getJSONObject(1).getString("content"))
    }

    @Test fun aPhotoGoesAsAJpegAndItsTextComesBack() = runTest {
        val service = Mistral { choice("```markdown\n# Spesa\n- [ ] pane\n```") }
        assertEquals(PhotoReading.Read("# Spesa\n- [ ] pane"), provider(service).readPhoto(mistral, "content://media/42"))
        val body = JSONObject(service.requests.single().body!!)
        assertEquals("text", body.getJSONObject("response_format").getString("type"))
        val content = body.getJSONArray("messages").getJSONObject(1).getJSONArray("content")
        val image = content.getJSONObject(0)
        assertEquals("image_url", image.getString("type"))
        val (kind, data) = image.getString("image_url").split(",")
        assertEquals("data:image/jpeg;base64", kind)
        assertTrue(Base64.getDecoder().decode(data).contentEquals(jpeg))
        assertEquals(PhotoTextProtocol.PROMPT, content.getJSONObject(1).getString("text"))
        // the uri itself never leaves the phone
        assertFalse(service.requests.single().body!!.contains("content://"))
        assertEquals(PhotoReading.NoText, provider(Mistral { choice("NO_TEXT") }).readPhoto(mistral, "p"))
        assertEquals(PhotoReading.Failed, provider(Mistral { choice("# Half", finish = "length") }).readPhoto(mistral, "p"))
    }

    @Test fun itsErrorsBecomeWhatTheUserCanDoAboutThem() = runTest {
        val cases = mapOf(
            HttpResponse(401, """{"detail":"Invalid API Key"}""") to AiExtraction.KeyRejected,
            // a good key of an account on the free plan, as it answered on 2026-12-21
            HttpResponse(402, """{"object":"error","message":"You need a subscription to access this API.","type":"billing_no_api_budget_configured","param":null,"code":"2314","raw_status_code":402}""") to AiExtraction.NoCredit,
            HttpResponse(429, """{"object":"error","message":"Rate limit exceeded","code":"1300"}""") to AiExtraction.RateLimited,
            HttpResponse(400, """{"object":"error","message":"API_KEY_INVALID is only Google's"}""") to AiExtraction.Failed,
            HttpResponse(422, """{"detail":[]}""") to AiExtraction.Failed,
            HttpResponse(503, "") to AiExtraction.Failed,
            HttpResponse(200, "<html>captive portal</html>") to AiExtraction.Failed,
        )
        cases.forEach { (answer, expected) -> assertEquals(answer.body, expected, provider(Mistral { answer }).extractTasks(mistral, note)) }
        assertEquals(AiExtraction.Offline, provider(Mistral { throw IOException("no route") }).extractTasks(mistral, note))
        assertEquals(AiTidy.KeyRejected, provider(Mistral { HttpResponse(401, "{}") }).tidyTask(mistral, task))
        assertEquals(AiTidy.NoCredit, provider(Mistral { HttpResponse(402, "{}") }).tidyTask(mistral, task))
        assertEquals(PhotoReading.NoCredit, provider(Mistral { HttpResponse(402, "{}") }).readPhoto(mistral, "p"))
        assertEquals(PhotoReading.RateLimited, provider(Mistral { HttpResponse(429, "{}") }).readPhoto(mistral, "p"))
    }

    @Test fun nothingLeavesThePhoneWithoutAKeyOrForAnotherService() = runTest {
        val service = Mistral { choice(tasks) }
        assertEquals(AiExtraction.KeyMissing, provider(service, key = null).extractTasks(mistral, note))
        assertEquals(AiTidy.KeyMissing, provider(service, key = null).tidyTask(mistral, task))
        assertEquals(PhotoReading.KeyMissing, provider(service, key = null).readPhoto(mistral, "p"))
        val google = AiEngine.Cloud(CloudAi.Google)
        assertEquals(AiExtraction.Unavailable, provider(service).extractTasks(google, note))
        assertEquals(AiTidy.Unavailable, provider(service).tidyTask(google, task))
        assertEquals(PhotoReading.Unavailable, provider(service).readPhoto(google, "p"))
        assertTrue(service.requests.isEmpty())
    }
}
