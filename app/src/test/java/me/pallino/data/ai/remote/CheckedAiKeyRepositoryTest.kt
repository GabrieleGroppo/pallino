package me.pallino.data.ai.remote

import me.pallino.data.ai.CloudAi
import me.pallino.data.ai.SaveAiKeyResult
import me.pallino.data.ai.SavedAiKey
import me.pallino.data.remote.HttpRequest
import me.pallino.data.remote.HttpResponse
import me.pallino.data.remote.HttpTransport
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Robolectric for org.json. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CheckedAiKeyRepositoryTest {
    private class Google(var answer: (HttpRequest) -> HttpResponse) : HttpTransport {
        val requests = mutableListOf<HttpRequest>()
        override fun send(request: HttpRequest): HttpResponse { requests += request; return answer(request) }
    }

    private val model = HttpResponse(200, """{"name":"models/gemini-3.5-flash-lite","displayName":"Gemini 3.5 Flash-Lite"}""")
    private val invalid = HttpResponse(400, """{"error":{"code":400,"status":"INVALID_ARGUMENT","details":[{"reason":"API_KEY_INVALID"}]}}""")

    private fun repository(google: Google, vault: GeminiAiProviderTest.Vault) =
        CheckedAiKeyRepository(mapOf(CloudAi.Google to vault), mapOf(CloudAi.Google to GeminiApi(google, Dispatchers.Unconfined)), Dispatchers.Unconfined)

    @Test fun aKeyIsCheckedWithGoogleBeforeItIsSavedAndShowsOnlyItsEnding() = runTest {
        val vault = GeminiAiProviderTest.Vault(key = null)
        val google = Google { invalid }
        val keys = repository(google, vault)
        assertNull(keys.observeKeys().first()[CloudAi.Google])
        assertEquals(SaveAiKeyResult.Rejected, keys.save(CloudAi.Google, "AIzaWrong"))
        assertNull(vault.key)
        google.answer = { throw IOException("offline") }
        assertEquals(SaveAiKeyResult.Offline, keys.save(CloudAi.Google, "AIzaGood9876"))
        assertNull(vault.key)
        google.answer = { model }
        assertEquals(SaveAiKeyResult.Saved, keys.save(CloudAi.Google, "  AIzaGood9876\n"))
        assertEquals("AIzaGood9876", vault.key)
        assertEquals(SavedAiKey("9876"), keys.observeKeys().first()[CloudAi.Google])
        val check = google.requests.last()
        assertEquals("GET", check.method)
        assertEquals("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite", check.url)
        assertEquals("AIzaGood9876", check.headers["x-goog-api-key"])
        assertNull(check.body)
    }

    @Test fun aBlankKeyIsNotSentAndAKeyOverQuotaIsStillGood() = runTest {
        val vault = GeminiAiProviderTest.Vault(key = null)
        val google = Google { HttpResponse(429, """{"error":{"code":429,"status":"RESOURCE_EXHAUSTED"}}""") }
        val keys = repository(google, vault)
        assertEquals(SaveAiKeyResult.Blank, keys.save(CloudAi.Google, "   "))
        assertTrue(google.requests.isEmpty())
        assertEquals(SaveAiKeyResult.Saved, keys.save(CloudAi.Google, "AIzaBusy1111"))
        google.answer = { HttpResponse(500, "") }
        assertEquals(SaveAiKeyResult.Failed(500), keys.save(CloudAi.Google, "AIzaOther2222"))
        assertEquals("AIzaBusy1111", vault.key)
    }

    @Test fun theKeyOnThePhoneIsReadAndCanBeRemoved() = runTest {
        val vault = GeminiAiProviderTest.Vault(key = "AIzaSaved5555")
        val keys = repository(Google { model }, vault)
        assertEquals(SavedAiKey("5555"), keys.observeKeys().first()[CloudAi.Google])
        keys.remove(CloudAi.Google)
        assertNull(keys.observeKeys().first()[CloudAi.Google])
        assertNull(vault.key)
    }

    @Test fun eachServiceChecksItsOwnKeyAndKeepsItApart() = runTest {
        val vaults = mapOf(CloudAi.Google to GeminiAiProviderTest.Vault("AIzaSaved5555"), CloudAi.Mistral to GeminiAiProviderTest.Vault(key = null))
        val google = Google { model }
        val mistral = Google { HttpResponse(401, """{"detail":"Invalid API Key"}""") }
        val keys = CheckedAiKeyRepository(
            vaults, mapOf(CloudAi.Google to GeminiApi(google, Dispatchers.Unconfined), CloudAi.Mistral to MistralApi(mistral, Dispatchers.Unconfined)),
            Dispatchers.Unconfined,
        )
        // before anybody has looked at the keys, saving one must not lose sight of the other
        assertEquals(SaveAiKeyResult.Rejected, keys.save(CloudAi.Mistral, "wrong"))
        mistral.answer = { HttpResponse(200, """{"id":"mistral-small-2603","object":"model"}""") }
        assertEquals(SaveAiKeyResult.Saved, keys.save(CloudAi.Mistral, "mistralGood9876"))
        assertEquals(mapOf(CloudAi.Google to SavedAiKey("5555"), CloudAi.Mistral to SavedAiKey("9876")), keys.observeKeys().first())
        val check = mistral.requests.last()
        assertEquals("GET", check.method)
        assertEquals("https://api.mistral.ai/v1/models/mistral-small-2603", check.url)
        assertEquals("Bearer mistralGood9876", check.headers["Authorization"])
        assertTrue(google.requests.isEmpty())
        keys.remove(CloudAi.Google)
        assertEquals(mapOf(CloudAi.Mistral to SavedAiKey("9876")), keys.observeKeys().first())
        assertNull(vaults.getValue(CloudAi.Google).key)
        assertEquals("mistralGood9876", vaults.getValue(CloudAi.Mistral).key)
    }
}
