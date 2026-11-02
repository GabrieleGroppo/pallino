package com.gabriele.pallino.data.account

import com.gabriele.pallino.data.account.local.SavedSession
import com.gabriele.pallino.data.account.local.SessionVault
import com.gabriele.pallino.data.account.remote.CloudAccountRepository
import com.gabriele.pallino.data.account.remote.CloudApi
import com.gabriele.pallino.data.account.remote.HttpRequest
import com.gabriele.pallino.data.account.remote.HttpResponse
import com.gabriele.pallino.data.account.remote.HttpTransport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

/** The account against a server that answers as pallino-cloud does (Robolectric, for org.json). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CloudAccountRepositoryTest {
    private class MemoryVault(var saved: SavedSession? = null) : SessionVault {
        override fun load() = saved
        override fun save(session: SavedSession) { saved = session }
        override fun clear() { saved = null }
    }

    /** One account, ada@example.com; tokens "t1", "t2"… ; [down] makes it unreachable. */
    private class Server : HttpTransport {
        val requests = mutableListOf<HttpRequest>()
        var first = "Ada"
        var last = "Lovelace"
        var down = false
        var valid = mutableSetOf<String>()
        private var issued = 0
        private fun user() = JSONObject().put("id", "u1").put("email", "ada@example.com").put("first_name", first).put("last_name", last)
        private fun error(status: Int, code: String, message: String) =
            HttpResponse(status, JSONObject().put("error", JSONObject().put("code", code).put("message", message)).toString())
        override fun send(request: HttpRequest): HttpResponse {
            java.net.URL(request.url) // as the app's transport: not an address throws
            if (down) throw IOException("connection refused")
            requests += request
            val path = request.url.substringAfter("8080")
            val body = request.body?.let(::JSONObject)
            val token = request.headers["Authorization"]?.removePrefix("Bearer ")
            return when {
                path == "/v1/auth/register" && request.method == "POST" ->
                    if (body!!.getString("email") == "ada@example.com") error(409, "email_exists", "email already registered")
                    else HttpResponse(201, user().put("email", body.getString("email")).toString())
                path == "/v1/auth/login" ->
                    if (body!!.getString("password") != "a passphrase long enough") error(401, "invalid_credentials", "invalid email or password")
                    else {
                        val t = "t${++issued}".also { valid += it }
                        HttpResponse(200, JSONObject().put("access_token", t).put("token_type", "Bearer")
                            .put("expires_at", "2026-11-03T12:00:00Z").put("user", user()).toString())
                    }
                token !in valid -> error(401, "unauthorized", "valid bearer token required")
                path == "/v1/auth/logout" -> { valid -= token!!; HttpResponse(204, "") }
                path == "/v1/users/me" && request.method == "GET" -> HttpResponse(200, user().toString())
                path == "/v1/users/me" && request.method == "PATCH" -> {
                    if (body!!.getString("last_name").isBlank()) return error(400, "invalid_input", "first_name and last_name must contain 1–100 characters")
                    first = body.getString("first_name"); last = body.getString("last_name")
                    HttpResponse(200, user().toString())
                }
                else -> error(404, "not_found", "not found")
            }
        }
    }

    private val now = Clock.fixed(Instant.parse("2026-11-02T12:00:00Z"), ZoneOffset.UTC)
    private val address = "http://10.0.2.2:8080"

    private fun repository(server: Server, vault: SessionVault = MemoryVault(), clock: Clock = now) =
        CloudAccountRepository(CloudApi(server, Dispatchers.Unconfined), vault, clock)

    @Test fun signsInKeepsTheSessionAndSignsOutOnTheServerToo() = runBlocking {
        val server = Server()
        val vault = MemoryVault()
        val account = repository(server, vault)
        assertEquals(CloudAccount.SignedOut, account.observeAccount().first())
        assertEquals(CloudResult.Failed(CloudError.WrongCredentials), account.signIn(address, "ada@example.com", "wrong"))
        val ada = CloudProfile("ada@example.com", "Ada", "Lovelace")
        assertEquals(CloudResult.Ok(ada), account.signIn("$address/", " ada@example.com ", "a passphrase long enough"))
        assertEquals(CloudAccount.SignedIn(address, ada), account.observeAccount().first())
        assertEquals("t1", vault.saved!!.token)
        assertEquals("application/json", server.requests.last().headers["Content-Type"])
        // the app started again: still signed in
        assertEquals(CloudAccount.SignedIn(address, ada), repository(server, vault).observeAccount().first())
        account.signOut()
        assertEquals(CloudAccount.SignedOut, account.observeAccount().first())
        assertNull(vault.saved)
        assertTrue("t1" !in server.valid)
    }

    @Test fun theProfileGoesBothWaysAndAnEndedSessionIsSaid() = runBlocking {
        val server = Server()
        val vault = MemoryVault()
        val account = repository(server, vault)
        account.signIn(address, "ada@example.com", "a passphrase long enough")
        server.first = "Augusta"
        assertEquals("Augusta", (account.fetchProfile() as CloudResult.Ok).value.firstName)
        assertEquals("Augusta", (account.observeAccount().first() as CloudAccount.SignedIn).profile.firstName)
        assertEquals("Byron", (account.updateProfile(" Ada ", "Byron") as CloudResult.Ok).value.lastName)
        assertEquals("PATCH", server.requests.last().method)
        assertEquals("Bearer t1", server.requests.last().headers["Authorization"])
        assertEquals(listOf("Ada", "Byron"), listOf(server.first, server.last))
        val refused = account.updateProfile("Ada", " ") as CloudResult.Failed
        assertEquals(CloudError.Rejected("first_name and last_name must contain 1–100 characters"), refused.error)
        // the password changed on another phone: every session ends
        server.valid.clear()
        assertEquals(CloudResult.Failed(CloudError.SessionEnded), account.fetchProfile())
        assertEquals(CloudAccount.Expired(address, "ada@example.com"), account.observeAccount().first())
        assertNull(vault.saved!!.token)
    }

    @Test fun aSessionPastItsEndIsExpiredWithoutAskingTheServer() = runBlocking {
        val server = Server()
        val vault = MemoryVault()
        repository(server, vault).signIn(address, "ada@example.com", "a passphrase long enough")
        val later = Clock.fixed(Instant.parse("2026-11-04T12:00:00Z"), ZoneOffset.UTC)
        val account = repository(server, vault, later)
        assertEquals(CloudAccount.Expired(address, "ada@example.com"), account.observeAccount().first())
        val asked = server.requests.size
        assertEquals(CloudResult.Failed(CloudError.SessionEnded), account.fetchProfile())
        assertEquals(asked, server.requests.size)
    }

    @Test fun registeringSignsInAndMistakesComeBackAsTheyAre() = runBlocking {
        val server = Server()
        val account = repository(server)
        assertEquals(CloudResult.Failed(CloudError.EmailTaken), account.register(address, "ada@example.com", "Ada", "Lovelace", "a passphrase long enough"))
        val made = account.register(address, "grace@example.com", "Grace", "Hopper", "a passphrase long enough")
        assertTrue(made is CloudResult.Ok)
        assertTrue(account.observeAccount().first() is CloudAccount.SignedIn)
        server.down = true
        assertEquals(CloudResult.Failed(CloudError.Unreachable), account.signIn(address, "ada@example.com", "a passphrase long enough"))
        assertEquals(CloudResult.Failed(CloudError.Unreachable), repository(Server()).signIn("not an address", "a@b.c", "x"))
    }
}
