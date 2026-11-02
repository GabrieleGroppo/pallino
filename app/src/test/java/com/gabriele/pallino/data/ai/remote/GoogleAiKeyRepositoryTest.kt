package com.gabriele.pallino.data.ai.remote

import com.gabriele.pallino.data.ai.SaveAiKeyResult
import com.gabriele.pallino.data.ai.SavedAiKey
import com.gabriele.pallino.data.remote.HttpRequest
import com.gabriele.pallino.data.remote.HttpResponse
import com.gabriele.pallino.data.remote.HttpTransport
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
class GoogleAiKeyRepositoryTest {
    private class Google(var answer: (HttpRequest) -> HttpResponse) : HttpTransport {
        val requests = mutableListOf<HttpRequest>()
        override fun send(request: HttpRequest): HttpResponse { requests += request; return answer(request) }
    }

    private val model = HttpResponse(200, """{"name":"models/gemini-3.5-flash-lite","displayName":"Gemini 3.5 Flash-Lite"}""")
    private val invalid = HttpResponse(400, """{"error":{"code":400,"status":"INVALID_ARGUMENT","details":[{"reason":"API_KEY_INVALID"}]}}""")

    private fun repository(google: Google, vault: GeminiAiProviderTest.Vault) =
        GoogleAiKeyRepository(vault, GeminiApi(google, Dispatchers.Unconfined), Dispatchers.Unconfined)

    @Test fun aKeyIsCheckedWithGoogleBeforeItIsSavedAndShowsOnlyItsEnding() = runTest {
        val vault = GeminiAiProviderTest.Vault(key = null)
        val google = Google { invalid }
        val keys = repository(google, vault)
        assertNull(keys.observeKey().first())
        assertEquals(SaveAiKeyResult.Rejected, keys.save("AIzaWrong"))
        assertNull(vault.key)
        google.answer = { throw IOException("offline") }
        assertEquals(SaveAiKeyResult.Offline, keys.save("AIzaGood9876"))
        assertNull(vault.key)
        google.answer = { model }
        assertEquals(SaveAiKeyResult.Saved, keys.save("  AIzaGood9876\n"))
        assertEquals("AIzaGood9876", vault.key)
        assertEquals(SavedAiKey("9876"), keys.observeKey().first())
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
        assertEquals(SaveAiKeyResult.Blank, keys.save("   "))
        assertTrue(google.requests.isEmpty())
        assertEquals(SaveAiKeyResult.Saved, keys.save("AIzaBusy1111"))
        google.answer = { HttpResponse(500, "") }
        assertEquals(SaveAiKeyResult.Failed(500), keys.save("AIzaOther2222"))
        assertEquals("AIzaBusy1111", vault.key)
    }

    @Test fun theKeyOnThePhoneIsReadAndCanBeRemoved() = runTest {
        val vault = GeminiAiProviderTest.Vault(key = "AIzaSaved5555")
        val keys = repository(Google { model }, vault)
        assertEquals(SavedAiKey("5555"), keys.observeKey().first())
        keys.remove()
        assertNull(keys.observeKey().first())
        assertNull(vault.key)
    }
}
