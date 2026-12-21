package me.pallino.data.ai.remote

import me.pallino.data.ai.AiEngine
import me.pallino.data.ai.CloudAi
import me.pallino.data.ai.LocalModel
import me.pallino.data.ai.PhotoReading
import me.pallino.data.ai.PhotoTextProtocol
import me.pallino.data.remote.HttpRequest
import me.pallino.data.remote.HttpResponse
import me.pallino.data.remote.HttpTransport
import java.io.IOException
import java.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The text of a photo with Gemini: what is sent, and what each answer becomes. Robolectric for org.json. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GeminiPhotoTextTest {
    private class Google(val answer: (HttpRequest) -> HttpResponse) : HttpTransport {
        val requests = mutableListOf<HttpRequest>()
        override fun send(request: HttpRequest): HttpResponse { requests += request; return answer(request) }
    }

    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 1, 2, 3)
    private val photo = "content://media/picker/0/42"

    private fun answer(text: String, finish: String = "STOP") = HttpResponse(200, JSONObject().put("candidates", JSONArray().put(
        JSONObject().put("content", JSONObject().put("parts", JSONArray()
            .put(JSONObject().put("text", "reading the page").put("thought", true))
            .put(JSONObject().put("text", text)))).put("finishReason", finish),
    )).toString())

    private fun provider(google: Google, key: String? = "AIzaTestKey0042", photos: (suspend (String) -> ByteArray?)? = { jpeg }) =
        CloudAiProvider(CloudAi.Google, GeminiAiProviderTest.Vault(key), GeminiApi(google, Dispatchers.Unconfined), Dispatchers.Unconfined, photos)

    @Test fun sendsThePhotoAsAJpegWithTheKeyInAHeaderAndGivesItsText() = runTest {
        val google = Google { answer("```markdown\n# Spesa\n- [ ] pane\n- [x] latte\n```") }
        val asked = mutableListOf<String>()
        val read = provider(google, photos = { uri -> asked += uri; jpeg }).readPhoto(AiEngine.Cloud(CloudAi.Google), photo)
        assertEquals(PhotoReading.Read("# Spesa\n- [ ] pane\n- [x] latte"), read)
        assertEquals(listOf(photo), asked)
        val request = google.requests.single()
        assertEquals("AIzaTestKey0042", request.headers["x-goog-api-key"])
        assertFalse(request.url.contains("AIza"))
        val body = JSONObject(request.body!!)
        assertEquals(PhotoTextProtocol.SYSTEM, body.getJSONObject("systemInstruction").getJSONArray("parts").getJSONObject(0).getString("text"))
        val parts = body.getJSONArray("contents").getJSONObject(0).getJSONArray("parts")
        val image = parts.getJSONObject(0).getJSONObject("inlineData")
        assertEquals("image/jpeg", image.getString("mimeType"))
        assertTrue(Base64.getDecoder().decode(image.getString("data")).contentEquals(jpeg))
        assertEquals(PhotoTextProtocol.PROMPT, parts.getJSONObject(1).getString("text"))
        // the uri itself never leaves the phone
        assertFalse(request.body!!.contains("content://"))
    }

    @Test fun aPhotoWithoutTextAndAnAnswerCutShort() = runTest {
        assertEquals(PhotoReading.NoText, provider(Google { answer("NO_TEXT") }).readPhoto(AiEngine.Cloud(CloudAi.Google), photo))
        assertEquals(PhotoReading.NoText, provider(Google { answer("  ") }).readPhoto(AiEngine.Cloud(CloudAi.Google), photo))
        assertEquals(PhotoReading.Failed, provider(Google { answer("# Half", finish = "MAX_TOKENS") }).readPhoto(AiEngine.Cloud(CloudAi.Google), photo))
    }

    @Test fun whatGoesWrongIsSaidAndNothingIsSentWithoutAKeyOrAPhoto() = runTest {
        val google = Google { error("not called") }
        assertEquals(PhotoReading.KeyMissing, provider(google, key = null).readPhoto(AiEngine.Cloud(CloudAi.Google), photo))
        assertEquals(PhotoReading.Unreadable, provider(google, photos = { null }).readPhoto(AiEngine.Cloud(CloudAi.Google), photo))
        assertEquals(PhotoReading.Unavailable, provider(google, photos = null).readPhoto(AiEngine.Cloud(CloudAi.Google), photo))
        assertEquals(PhotoReading.Unavailable, provider(google).readPhoto(AiEngine.OnDevice(LocalModel.Gemma4E2B), photo))
        assertTrue(google.requests.isEmpty())
        assertEquals(PhotoReading.KeyRejected, provider(Google { HttpResponse(403, "{}") }).readPhoto(AiEngine.Cloud(CloudAi.Google), photo))
        assertEquals(PhotoReading.RateLimited, provider(Google { HttpResponse(429, "{}") }).readPhoto(AiEngine.Cloud(CloudAi.Google), photo))
        assertEquals(PhotoReading.Offline, provider(Google { throw IOException("no route") }).readPhoto(AiEngine.Cloud(CloudAi.Google), photo))
        assertEquals(PhotoReading.Failed, provider(Google { HttpResponse(500, "{}") }).readPhoto(AiEngine.Cloud(CloudAi.Google), photo))
    }
}
