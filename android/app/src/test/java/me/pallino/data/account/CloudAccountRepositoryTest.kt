package me.pallino.data.account

import me.pallino.data.account.local.SavedSession
import me.pallino.data.account.local.SessionVault
import me.pallino.data.account.remote.CloudAccountRepository
import me.pallino.data.account.remote.HttpCloudApi
import me.pallino.data.account.remote.VaultCloudSession
import me.pallino.data.remote.CloudHttp
import me.pallino.data.remote.HttpRequest
import me.pallino.data.remote.HttpResponse
import me.pallino.data.remote.HttpTransport
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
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
import java.time.Duration
import java.time.Instant

/** The account and its session against a server that answers as pallino-cloud does (Robolectric, for org.json). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CloudAccountRepositoryTest {
    /**
     * One account, ada@example.com. Sessions as the backend keeps them: access tokens "a1", "a2"… for 15 minutes,
     * refresh tokens "r1", "r2"… spent when used, each pair "aN"/"rN" made from the refresh token before it. A spent
     * one that comes back is a retry while the pair made from it hasn't been used: that pair is withdrawn and a new
     * one takes its place. Any other spent one ends its session. [down] makes it unreachable; [loseNextAnswer] does
     * the work of the next request and then loses the answer.
     */
    class Server(private val clock: Clock) : HttpTransport {
        val requests = mutableListOf<HttpRequest>()
        var first = "Ada"
        var last = "Lovelace"
        var down = false
        var loseNextAnswer = false
        var deleted = false
        /** Whether it can send emails; null: a server from before it could. */
        var sendsEmails: Boolean? = true
        /** How long a refresh takes, to make two calls meet. */
        var refreshDelayMs = 0L
        val access = mutableMapOf<String, Instant>()
        /** refresh token → spent */
        val refresh = mutableMapOf<String, Boolean>()
        /** refresh token → the one it was made from (null after a login) */
        private val madeFrom = mutableMapOf<String, String?>()
        /** access tokens presented at least once */
        private val used = mutableSetOf<String>()
        private var issued = 0
        private fun user() = JSONObject().put("id", "u1").put("username", "ada").put("email", "ada@example.com")
            .put("first_name", first).put("last_name", last).put("created_at", "2026-11-01T00:00:00Z")
        private fun error(status: Int, code: String, message: String) =
            HttpResponse(status, JSONObject().put("error", JSONObject().put("code", code).put("message", message)).toString())
        private fun tokens(from: String? = null): JSONObject {
            issued++
            val expires = clock.instant().plus(Duration.ofMinutes(15))
            access["a$issued"] = expires
            refresh["r$issued"] = false
            madeFrom["r$issued"] = from
            return JSONObject().put("access_token", "a$issued").put("refresh_token", "r$issued").put("token_type", "Bearer")
                .put("expires_at", expires.toString()).put("refresh_expires_at", clock.instant().plus(Duration.ofDays(90)).toString())
        }
        fun endEverySession() { access.clear(); refresh.clear() }

        @Synchronized
        override fun send(request: HttpRequest): HttpResponse {
            java.net.URL(request.url) // as the app's transport: not an address throws
            if (down) throw IOException("connection refused")
            requests += request
            val answer = answer(request)
            if (loseNextAnswer) {
                loseNextAnswer = false
                throw IOException("connection reset")
            }
            return answer
        }

        private fun answer(request: HttpRequest): HttpResponse {
            val path = request.url.substringAfter("8080")
            val body = request.body?.let(::JSONObject)
            val token = request.headers["Authorization"]?.removePrefix("Bearer ")
            if (token != null && access[token]?.isAfter(clock.instant()) == true) used += token
            return when {
                path == "/v1/auth/register" && request.method == "POST" ->
                    if (body!!.getString("email") == "ada@example.com") error(409, "email_exists", "email already registered")
                    else HttpResponse(201, user().put("email", body.getString("email")).toString())
                path == "/v1/auth/login" ->
                    if (body!!.getString("password") != "a passphrase long enough") error(401, "invalid_credentials", "invalid email or password")
                    else HttpResponse(200, tokens().put("user", user()).toString())
                path == "/v1/auth/password/forgot" -> when (sendsEmails) {
                    true -> HttpResponse(202, "")
                    false -> error(503, "disabled", "disabled")
                    null -> HttpResponse(404, "404 page not found\n") // as Go answers a route it doesn't have
                }
                path == "/v1/auth/refresh" -> {
                    Thread.sleep(refreshDelayMs)
                    val r = body!!.getString("refresh_token")
                    when (refresh[r]) {
                        null -> error(401, "unauthorized", "valid bearer token required")
                        true -> {
                            // the pair made from r, if no one has used it: its answer never reached the phone
                            val unused = madeFrom.entries.firstOrNull { (next, from) ->
                                from == r && refresh[next] == false && "a" + next.removePrefix("r") !in used
                            }?.key
                            if (unused == null) { endEverySession(); error(401, "unauthorized", "valid bearer token required") }
                            else {
                                refresh[unused] = true
                                access.remove("a" + unused.removePrefix("r"))
                                HttpResponse(200, tokens(from = r).toString())
                            }
                        }
                        false -> { refresh[r] = true; HttpResponse(200, tokens(from = r).toString()) }
                    }
                }
                access[token]?.isAfter(clock.instant()) != true -> error(401, "unauthorized", "valid bearer token required")
                path == "/v1/auth/logout" -> { endEverySession(); HttpResponse(204, "") }
                path == "/v1/users/me/delete" ->
                    if (body!!.getString("password") != "a passphrase long enough") error(401, "invalid_credentials", "invalid username, email or password")
                    else { deleted = true; endEverySession(); HttpResponse(204, "") }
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

    private val clock = MovingClock(Instant.parse("2026-11-02T12:00:00Z"))
    private val address = "http://10.0.2.2:8080"
    private val ada = CloudProfile("ada@example.com", "Ada", "Lovelace", "u1")

    private fun repository(server: Server, vault: SessionVault = MemoryVault(), io: CoroutineDispatcher = Dispatchers.Unconfined): CloudAccountRepository {
        val api = HttpCloudApi(CloudHttp(server, io))
        return CloudAccountRepository(api, VaultCloudSession(api, vault, clock))
    }

    private fun Server.refreshes() = requests.count { it.url.endsWith("/v1/auth/refresh") }

    @Test fun signsInKeepsTheSessionAndSignsOutOnTheServerToo() = runBlocking {
        val server = Server(clock)
        val vault = MemoryVault()
        val account = repository(server, vault)
        assertEquals(CloudAccount.SignedOut, account.observeAccount().first())
        assertEquals(CloudResult.Failed(CloudError.WrongCredentials), account.signIn(address, "ada@example.com", "wrong"))
        assertEquals(CloudResult.Ok(ada), account.signIn("$address/", " ada@example.com ", "a passphrase long enough"))
        assertEquals(CloudAccount.SignedIn(address, ada), account.observeAccount().first())
        assertEquals(listOf("a1", "r1"), listOf(vault.saved!!.token, vault.saved!!.refreshToken))
        assertEquals("application/json", server.requests.last().headers["Content-Type"])
        // the app started again: still signed in
        assertEquals(CloudAccount.SignedIn(address, ada), repository(server, vault).observeAccount().first())
        account.signOut()
        assertEquals(CloudAccount.SignedOut, account.observeAccount().first())
        assertNull(vault.saved)
        assertTrue(server.access.isEmpty())
    }

    @Test fun theProfileGoesBothWaysAndAnEndedSessionIsSaid() = runBlocking {
        val server = Server(clock)
        val vault = MemoryVault()
        val account = repository(server, vault)
        account.signIn(address, "ada@example.com", "a passphrase long enough")
        server.first = "Augusta"
        assertEquals("Augusta", (account.fetchProfile() as CloudResult.Ok).value.firstName)
        assertEquals("Augusta", (account.observeAccount().first() as CloudAccount.SignedIn).profile.firstName)
        assertEquals("Byron", (account.updateProfile(" Ada ", "Byron") as CloudResult.Ok).value.lastName)
        assertEquals("PATCH", server.requests.last().method)
        assertEquals("Bearer a1", server.requests.last().headers["Authorization"])
        assertEquals(listOf("Ada", "Byron"), listOf(server.first, server.last))
        val refused = account.updateProfile("Ada", " ") as CloudResult.Failed
        assertEquals(CloudError.Rejected("first_name and last_name must contain 1–100 characters"), refused.error)
        // the password changed on another phone: every session ends, refresh tokens too
        server.endEverySession()
        assertEquals(CloudResult.Failed(CloudError.SessionEnded), account.fetchProfile())
        assertEquals(CloudAccount.Expired(address, "ada@example.com"), account.observeAccount().first())
        assertNull(vault.saved!!.token)
        assertNull(vault.saved!!.refreshToken)
    }

    @Test fun anAccessTokenAboutToEndIsRenewedBeforeTheCall() = runBlocking {
        val server = Server(clock)
        val vault = MemoryVault()
        val account = repository(server, vault)
        account.signIn(address, "ada@example.com", "a passphrase long enough")
        clock.advance(Duration.ofMinutes(14).plusSeconds(30))
        assertTrue(account.fetchProfile() is CloudResult.Ok)
        assertEquals(listOf("/v1/auth/refresh", "/v1/users/me"), server.requests.takeLast(2).map { it.url.substringAfter("8080") })
        assertEquals("Bearer a2", server.requests.last().headers["Authorization"])
        assertEquals(listOf("a2", "r2"), listOf(vault.saved!!.token, vault.saved!!.refreshToken))
        assertEquals(true, server.refresh["r1"])
        // the whole day later the session is still there: every renewal starts the 90 days again
        clock.advance(Duration.ofDays(1))
        assertTrue(account.fetchProfile() is CloudResult.Ok)
        assertEquals(CloudAccount.SignedIn(address, ada), account.observeAccount().first())
    }

    @Test fun aTokenTheServerRefusesIsRenewedOnceAndTheCallRepeated() = runBlocking {
        val server = Server(clock)
        val vault = MemoryVault()
        val account = repository(server, vault)
        account.signIn(address, "ada@example.com", "a passphrase long enough")
        server.access.clear() // ended early on the server, the refresh token still good
        assertTrue(account.fetchProfile() is CloudResult.Ok)
        assertEquals(1, server.refreshes())
        assertEquals("a2", vault.saved!!.token)
    }

    @Test fun noNetworkKeepsTheSession() = runBlocking {
        val server = Server(clock)
        val vault = MemoryVault()
        val account = repository(server, vault)
        account.signIn(address, "ada@example.com", "a passphrase long enough")
        clock.advance(Duration.ofMinutes(20))
        server.down = true
        assertEquals(CloudResult.Failed(CloudError.Unreachable), account.fetchProfile())
        assertEquals(CloudAccount.SignedIn(address, ada), account.observeAccount().first())
        assertEquals("r1", vault.saved!!.refreshToken)
        server.down = false
        assertTrue(account.fetchProfile() is CloudResult.Ok)
    }

    @Test fun twoCallsAtOnceRenewOnce() = runBlocking {
        val server = Server(clock).apply { refreshDelayMs = 200 }
        val vault = MemoryVault()
        val account = repository(server, vault, Dispatchers.IO)
        account.signIn(address, "ada@example.com", "a passphrase long enough")
        clock.advance(Duration.ofMinutes(16))
        val one = async(Dispatchers.Default) { account.fetchProfile() }
        val two = async(Dispatchers.Default) { account.updateProfile("Ada", "Byron") }
        assertTrue(one.await() is CloudResult.Ok)
        assertTrue(two.await() is CloudResult.Ok)
        // a second refresh with the spent r1 would have withdrawn the pair the other call got, and that call's next
        // refresh would have ended the session
        assertEquals(1, server.refreshes())
        assertTrue(account.observeAccount().first() is CloudAccount.SignedIn)
    }

    @Test fun aRenewalWhoseAnswerIsLostIsAskedAgainWithTheSameToken() = runBlocking {
        val server = Server(clock)
        val vault = MemoryVault()
        val account = repository(server, vault)
        account.signIn(address, "ada@example.com", "a passphrase long enough")
        clock.advance(Duration.ofMinutes(16))
        server.loseNextAnswer = true
        assertEquals(CloudResult.Failed(CloudError.Unreachable), account.fetchProfile())
        // the server spent r1 and the phone never saw r2: it keeps r1 and is still signed in
        assertEquals("r1", vault.saved!!.refreshToken)
        assertEquals(CloudAccount.SignedIn(address, ada), account.observeAccount().first())
        // r1 again: r2, never used, is withdrawn and r3 takes its place
        assertTrue(account.fetchProfile() is CloudResult.Ok)
        assertEquals(2, server.refreshes())
        assertEquals(listOf("a3", "r3"), listOf(vault.saved!!.token, vault.saved!!.refreshToken))
        assertEquals(CloudAccount.SignedIn(address, ada), account.observeAccount().first())
    }

    @Test fun aSpentTokenUsedAgainAfterItsPairWasUsedEndsTheSession() = runBlocking {
        val server = Server(clock)
        val vault = MemoryVault()
        val account = repository(server, vault)
        account.signIn(address, "ada@example.com", "a passphrase long enough")
        val beforeRenewal = vault.saved!!
        clock.advance(Duration.ofMinutes(16))
        assertTrue(account.fetchProfile() is CloudResult.Ok) // r1 spent, a2 used
        // a copy of the session from before the renewal (a restored file): r1 isn't a retry any more
        vault.saved = beforeRenewal
        val restored = repository(server, vault)
        assertEquals(CloudResult.Failed(CloudError.SessionEnded), restored.fetchProfile())
        assertEquals(CloudAccount.Expired(address, "ada@example.com"), restored.observeAccount().first())
        assertNull(vault.saved!!.refreshToken)
    }

    @Test fun aSessionPastItsRenewalEndIsExpiredWithoutAskingTheServer() = runBlocking {
        val server = Server(clock)
        val vault = MemoryVault()
        repository(server, vault).signIn(address, "ada@example.com", "a passphrase long enough")
        clock.advance(Duration.ofDays(91))
        val account = repository(server, vault)
        assertEquals(CloudAccount.Expired(address, "ada@example.com"), account.observeAccount().first())
        val asked = server.requests.size
        assertEquals(CloudResult.Failed(CloudError.SessionEnded), account.fetchProfile())
        assertEquals(asked, server.requests.size)
    }

    @Test fun aSessionSavedBeforeRenewalsLastsAsLongAsItsToken() = runBlocking {
        val server = Server(clock)
        server.access["old"] = clock.instant().plus(Duration.ofHours(10))
        val vault = MemoryVault(SavedSession(address, ada, "old", clock.instant().plus(Duration.ofHours(10))))
        val account = repository(server, vault)
        assertEquals(CloudAccount.SignedIn(address, ada), account.observeAccount().first())
        assertTrue(account.fetchProfile() is CloudResult.Ok)
        clock.advance(Duration.ofHours(11))
        assertEquals(CloudResult.Failed(CloudError.SessionEnded), account.fetchProfile())
        assertEquals(CloudAccount.Expired(address, "ada@example.com"), account.observeAccount().first())
        assertEquals(0, server.refreshes())
    }

    @Test fun deletingTheAccountAsksThePasswordAndSignsOut() = runBlocking {
        val server = Server(clock)
        val vault = MemoryVault()
        val account = repository(server, vault)
        account.signIn(address, "ada@example.com", "a passphrase long enough")
        // a wrong password is not an ended session: nothing renewed, still signed in
        assertEquals(CloudResult.Failed(CloudError.WrongCredentials), account.deleteAccount("not the password"))
        assertEquals(0, server.refreshes())
        assertEquals(CloudAccount.SignedIn(address, ada), account.observeAccount().first())
        server.down = true
        assertEquals(CloudResult.Failed(CloudError.Unreachable), account.deleteAccount("a passphrase long enough"))
        assertEquals(CloudAccount.SignedIn(address, ada), account.observeAccount().first())
        server.down = false
        assertEquals(CloudResult.Ok(Unit), account.deleteAccount("a passphrase long enough"))
        assertTrue(server.deleted)
        assertEquals(CloudAccount.SignedOut, account.observeAccount().first())
        assertNull(vault.saved)
    }

    @Test fun aLinkToANewPasswordIsAskedWithoutASession() = runBlocking {
        val server = Server(clock)
        val account = repository(server)
        assertEquals(CloudResult.Ok(Unit), account.forgotPassword("$address/ ", " ada@example.com "))
        val asked = server.requests.single()
        assertEquals("$address/v1/auth/password/forgot", asked.url)
        assertEquals("""{"email":"ada@example.com"}""", asked.body)
        assertNull(asked.headers["Authorization"])
        assertEquals(CloudAccount.SignedOut, account.observeAccount().first())
        // a server without email, and one from before this
        for (sends in listOf(false, null)) {
            server.sendsEmails = sends
            assertEquals(CloudResult.Failed(CloudError.Rejected("This server can't send emails: ask whoever runs it")), account.forgotPassword(address, "ada@example.com"))
        }
        server.down = true
        assertEquals(CloudResult.Failed(CloudError.Unreachable), account.forgotPassword(address, "ada@example.com"))
    }

    @Test fun registeringSignsInAndMistakesComeBackAsTheyAre() = runBlocking {
        val server = Server(clock)
        val account = repository(server)
        assertEquals(CloudResult.Failed(CloudError.EmailTaken), account.register(address, "ada@example.com", "Ada", "Lovelace", "a passphrase long enough"))
        val made = account.register(address, "grace@example.com", "Grace", "Hopper", "a passphrase long enough")
        assertTrue(made is CloudResult.Ok)
        assertTrue(account.observeAccount().first() is CloudAccount.SignedIn)
        server.down = true
        assertEquals(CloudResult.Failed(CloudError.Unreachable), account.signIn(address, "ada@example.com", "a passphrase long enough"))
        assertEquals(CloudResult.Failed(CloudError.Unreachable), repository(Server(clock)).signIn("not an address", "a@b.c", "x"))
    }
}
