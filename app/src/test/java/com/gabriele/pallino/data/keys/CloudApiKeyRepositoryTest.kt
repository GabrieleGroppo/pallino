package com.gabriele.pallino.data.keys

import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.account.CloudAccount
import com.gabriele.pallino.data.account.CloudError
import com.gabriele.pallino.data.account.CloudProfile
import com.gabriele.pallino.data.account.CloudResult
import com.gabriele.pallino.data.account.remote.CloudSession
import com.gabriele.pallino.data.keys.remote.CloudApiKeyRepository
import com.gabriele.pallino.data.keys.remote.HttpApiKeysApi
import com.gabriele.pallino.data.remote.CloudHttp
import com.gabriele.pallino.data.remote.CloudJson
import com.gabriele.pallino.data.remote.HttpRequest
import com.gabriele.pallino.data.remote.HttpResponse
import com.gabriele.pallino.data.remote.HttpTransport
import com.gabriele.pallino.data.sync.AgentCapabilities
import com.gabriele.pallino.data.sync.CapabilitiesRepository
import com.gabriele.pallino.data.sync.ServerCapabilities
import com.gabriele.pallino.data.sync.remote.CapabilitiesDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** The API keys of an account against a server that answers as pallino-cloud's /v1/keys does (API.md, «Chiavi API»). */
class CloudApiKeyRepositoryTest {
    private val password = "a passphrase long enough"
    private val casa = SpaceId("casa-here")
    private val lavoro = SpaceId("lavoro-here")

    /**
     * The account's keys, newest first, as the server keeps them; a refusal for what it refuses. The spaces on the
     * account are "r-casa", "r-lavoro" and "r-elsewhere" (not on this phone).
     */
    private inner class Server : HttpTransport {
        val requests = mutableListOf<HttpRequest>()
        val keys = mutableListOf<JsonObject>()
        var max = 20
        private var made = 0
        private val spaces = setOf("r-casa", "r-lavoro", "r-elsewhere")

        fun key(name: String, grants: JsonArray, lastUsed: String? = null): JsonObject {
            made++
            return buildJsonObject {
                put("id", "00000000-0000-0000-0000-00000000000$made")
                put("name", name)
                put("created_at", "2026-11-18T09:00:00.123456Z")
                put("expires_at", JsonNull)
                put("last_used_at", lastUsed?.let(::JsonPrimitive) ?: JsonNull)
                put("expired", false)
                put("grants", grants)
            }.also { keys.add(0, it) }
        }

        private fun error(status: Int, code: String) =
            HttpResponse(status, """{"error":{"code":"$code","message":"${code.replace('_', ' ')}"}}""")

        /** What GrantsFault refuses: a space twice or unknown, a grant without actions, an action without read. */
        private fun badGrants(grants: JsonArray): Boolean {
            val seen = mutableSetOf<String>()
            return grants.any { g ->
                val space = g.jsonObject.getValue("space_id").jsonPrimitive.content
                val actions = g.jsonObject.getValue("actions").jsonObject.mapValues { (_, v) -> v.jsonArray.map { it.jsonPrimitive.content } }
                !seen.add(space) || actions.values.all { it.isEmpty() } ||
                    actions.values.any { a -> a.size != a.toSet().size || a.any { it != "read" && it != "create" && "read" !in a } }
            }
        }

        override fun send(request: HttpRequest): HttpResponse {
            requests += request
            val path = request.url.substringAfter("example.org")
            val body = request.body?.let { Json.parseToJsonElement(it).jsonObject }
            if (request.headers["Authorization"] != "Bearer a1") return error(401, "unauthorized")
            val id = path.removePrefix("/v1/keys/").takeIf { path.startsWith("/v1/keys/") }
            val index = keys.indexOfFirst { it.getValue("id").jsonPrimitive.content == id }
            return when {
                request.method == "GET" && path == "/v1/keys" -> HttpResponse(200, JsonArray(keys).toString())
                request.method == "POST" && path == "/v1/keys" -> {
                    // the server refuses a field it doesn't expect
                    if (!setOf("name", "password", "expires_at", "grants").containsAll(body!!.keys)) return error(400, "invalid_json")
                    if (body["password"]?.jsonPrimitive?.content != password) return error(401, "invalid_credentials")
                    val grants = body.getValue("grants").jsonArray
                    if (badGrants(grants)) return error(400, "invalid_input")
                    if (grants.any { it.jsonObject.getValue("space_id").jsonPrimitive.content !in spaces }) return error(404, "not_found")
                    if (keys.size >= max) return error(409, "too_many_keys")
                    val made = key(body.getValue("name").jsonPrimitive.content, grants)
                    val expires = body["expires_at"]?.jsonPrimitive?.contentOrNull
                    keys[0] = JsonObject(made + ("expires_at" to (expires?.let(::JsonPrimitive) ?: JsonNull)))
                    HttpResponse(201, JsonObject(keys[0] + ("secret" to JsonPrimitive("pallino_" + "s".repeat(43)))).toString())
                }
                request.method == "PATCH" && id != null -> {
                    if (!setOf("name", "password", "grants").containsAll(body!!.keys)) return error(400, "invalid_json")
                    val grants = body["grants"]?.takeIf { it != JsonNull }?.jsonArray
                    if (grants != null && body["password"]?.jsonPrimitive?.content != password) return error(401, "invalid_credentials")
                    if (index < 0) return error(404, "not_found")
                    if (grants != null && badGrants(grants)) return error(400, "invalid_input")
                    val changed = buildMap<String, JsonElement> {
                        putAll(this@Server.keys[index])
                        body["name"]?.let { put("name", it) }
                        grants?.let { put("grants", it) }
                    }
                    keys[index] = JsonObject(changed)
                    HttpResponse(200, keys[index].toString())
                }
                request.method == "DELETE" && id != null -> if (index < 0) error(404, "not_found") else HttpResponse(204, "").also { keys.removeAt(index) }
                else -> error(404, "not_found")
            }
        }
    }

    /** Signed in for good: what the real session does with an ended one (renew, then give up) is counted. */
    private class Session : CloudSession {
        override val account: StateFlow<CloudAccount> =
            MutableStateFlow(CloudAccount.SignedIn("https://cloud.example.org", CloudProfile("ada@example.org", "Ada", "L", "u1")))
        var ended = false
        override suspend fun <T> authorized(call: suspend (server: String, token: String) -> CloudResult<T>): CloudResult<T> =
            call("https://cloud.example.org", "a1").also { if (it is CloudResult.Failed && it.error == CloudError.SessionEnded) ended = true }
    }

    private val agent = AgentCapabilities(
        20, 200,
        mapOf(
            "note" to listOf("read", "create", "edit", "organize", "delete"),
            "project" to listOf("read", "create", "rename", "delete"),
            "task" to listOf("read", "create", "edit", "complete", "reschedule", "delete"),
        ),
    )

    private class Capabilities(agent: AgentCapabilities?) : CapabilitiesRepository {
        val known = MutableStateFlow<ServerCapabilities?>(ServerCapabilities(protocol = 2, agent = agent))
        override suspend fun capabilities(): CloudResult<ServerCapabilities> = CloudResult.Ok(known.value!!)
        override fun observeCapabilities(): Flow<ServerCapabilities?> = known
    }

    private class Spaces(map: Map<SpaceId, String>) : KeySpaces {
        val onAccount = MutableStateFlow(map)
        override fun observeOnAccount(): Flow<Map<SpaceId, String>> = onAccount
    }

    private val server = Server()
    private val session = Session()
    private val capabilities = Capabilities(agent)
    private val spaces = Spaces(mapOf(casa to "r-casa", lavoro to "r-lavoro"))
    private val keys = CloudApiKeyRepository(session, HttpApiKeysApi(CloudHttp(server, Dispatchers.Unconfined)), spaces, capabilities)

    private fun grants(vararg grants: Pair<String, Map<String, List<String>>>) = JsonArray(grants.map { (space, actions) ->
        buildJsonObject {
            put("space_id", space)
            put("actions", JsonObject(actions.mapValues { (_, a) -> JsonArray(a.map(::JsonPrimitive)) }))
        }
    })

    private fun sent(): JsonObject = Json.parseToJsonElement(server.requests.last().body!!).jsonObject

    private val task = KeyKind.Task
    private val note = KeyKind.Note
    private val read = KeyAction.Read
    private val complete = KeyAction("complete")

    @Test fun keysAreListedWithWhatTheyMayDoOnTheSpacesHere() = runBlocking {
        server.key("Claude", grants("r-casa" to mapOf("task" to listOf("read", "complete"), "note" to emptyList()), "r-elsewhere" to mapOf("note" to listOf("read"))),
            lastUsed = "2026-11-18T10:00:00Z")
        val list = (keys.keys() as KeyResult.Done).value
        val claude = list.single()
        assertEquals("Claude", claude.name)
        assertEquals(Instant.parse("2026-11-18T10:00:00Z"), claude.lastUsedAt)
        assertNull(claude.expiresAt)
        assertEquals(listOf(KeyGrant(casa, mapOf(task to setOf(read, complete), note to emptySet()))), claude.grants)
        assertEquals(1, claude.otherSpaces)
    }

    @Test fun aKeyIsMadeWithItsSecretAndOnlyTheGrantsWithActions() = runBlocking {
        val until = Instant.parse("2026-12-18T09:30:15.987Z")
        val made = keys.create(" Claude Desktop ", until,
            listOf(KeyGrant(casa, mapOf(task to setOf(read, complete), note to emptySet())), KeyGrant(lavoro, mapOf(note to emptySet()))), password)
        val new = (made as KeyResult.Done).value
        assertTrue(new.secret.startsWith("pallino_"))
        assertEquals("Claude Desktop", new.key.name)
        val body = sent()
        assertEquals(setOf("name", "password", "expires_at", "grants"), body.keys)
        // to the second, as RFC 3339
        assertEquals("2026-12-18T09:30:15Z", body.getValue("expires_at").jsonPrimitive.content)
        assertEquals(grants("r-casa" to mapOf("task" to listOf("read", "complete"))), body.getValue("grants"))
        assertEquals(Instant.parse("2026-12-18T09:30:15Z"), new.key.expiresAt)
        assertEquals(listOf(KeyGrant(casa, mapOf(task to setOf(read, complete)))), new.key.grants)
    }

    @Test fun aKeyThatDoesntExpireSaysSo() = runBlocking {
        keys.create("Script", null, emptyList(), password)
        assertEquals(JsonNull, sent().getValue("expires_at"))
        assertEquals(JsonArray(emptyList()), sent().getValue("grants"))
    }

    @Test fun aWrongPasswordIsARefusalAndTheSessionGoesOn() = runBlocking {
        assertEquals(KeyResult.Refused(KeyRefusal.WrongPassword), keys.create("Claude", null, emptyList(), "wrong"))
        assertFalse(session.ended)
        assertTrue(server.keys.isEmpty())
        server.key("Claude", grants())
        val id = ApiKeyId(server.keys[0].getValue("id").jsonPrimitive.content)
        assertEquals(KeyResult.Refused(KeyRefusal.WrongPassword), keys.edit(id, grants = emptyList(), password = "wrong"))
        assertFalse(session.ended)
    }

    @Test fun tooManyKeysIsARefusal() = runBlocking {
        server.max = 0
        assertEquals(KeyResult.Refused(KeyRefusal.TooManyKeys), keys.create("Claude", null, emptyList(), password))
    }

    @Test fun aSpaceNotYetOnTheAccountIsRefusedBeforeAsking() = runBlocking {
        val notSent = SpaceId("only-here")
        assertEquals(KeyResult.Refused(KeyRefusal.NotOnAccount),
            keys.create("Claude", null, listOf(KeyGrant(notSent, mapOf(task to setOf(read)))), password))
        assertTrue(server.requests.isEmpty())
    }

    @Test fun renamingSendsTheNameAlone() = runBlocking {
        server.key("Claude", grants("r-casa" to mapOf("task" to listOf("read"))))
        val id = ApiKeyId(server.keys[0].getValue("id").jsonPrimitive.content)
        val renamed = (keys.edit(id, name = " Claude Code ") as KeyResult.Done).value
        assertEquals("Claude Code", renamed.name)
        assertEquals(JsonObject(mapOf("name" to JsonPrimitive("Claude Code"))), sent())
        assertEquals(listOf(KeyGrant(casa, mapOf(task to setOf(read)))), renamed.grants)
    }

    @Test fun newGrantsReplaceThoseHereAndKeepThoseOnOtherSpaces() = runBlocking {
        server.key("Claude", grants("r-casa" to mapOf("task" to listOf("read")), "r-elsewhere" to mapOf("note" to listOf("read", "edit"))))
        val id = ApiKeyId(server.keys[0].getValue("id").jsonPrimitive.content)
        val changed = (keys.edit(id, grants = listOf(KeyGrant(lavoro, mapOf(note to setOf(read)))), password = password) as KeyResult.Done).value
        val body = sent()
        assertEquals(setOf("password", "grants"), body.keys)
        assertEquals(grants("r-lavoro" to mapOf("note" to listOf("read")), "r-elsewhere" to mapOf("note" to listOf("read", "edit"))), body.getValue("grants"))
        assertEquals(listOf(KeyGrant(lavoro, mapOf(note to setOf(read)))), changed.grants)
        assertEquals(1, changed.otherSpaces)
    }

    @Test fun aKeyRevokedIsGoneAndOneUnknownIsNotFound() = runBlocking {
        server.key("Claude", grants())
        val id = ApiKeyId(server.keys[0].getValue("id").jsonPrimitive.content)
        assertEquals(KeyResult.Done(Unit), keys.revoke(id))
        assertEquals(KeyResult.Done(emptyList<ApiKey>()), keys.keys())
        assertEquals(KeyResult.Refused(KeyRefusal.NotFound), keys.revoke(id))
        assertEquals(KeyResult.Refused(KeyRefusal.NotFound), keys.edit(id, grants = emptyList(), password = password))
    }

    @Test fun aServerWithoutKeysOffersNoneAndIsNotAsked() = runBlocking {
        capabilities.known.value = ServerCapabilities(protocol = 2)
        assertNull(keys.observeOffer().first())
        assertEquals(KeyResult.Refused(KeyRefusal.NotAvailable), keys.keys())
        assertTrue(server.requests.isEmpty())
    }

    @Test fun theOfferHasTheKindsInTheirOrderAndTheServersActions() = runBlocking {
        val offer = keys.observeOffer().first()!!
        assertEquals(20, offer.maxKeys)
        assertEquals(listOf(task, note, KeyKind.Project), offer.actions.keys.toList())
        assertEquals(listOf("read", "create", "edit", "complete", "reschedule", "delete"), offer.actions.getValue(task).map { it.name })
        assertEquals(setOf(casa, lavoro), keys.observeGrantable().first())
    }

    @Test fun theCapabilitiesSayWhatKeysMayDo() {
        // GET /v1/capabilities as API.md shows it
        val json = """{"push_project_id":"","sync":{"protocol":2,"kinds":["project","note","task"],"sharing":true},
            "agent":{"keys":20,"page":200,"actions":{"project":["read","create","rename","delete"],
            "note":["read","create","edit","organize","delete"],"task":["read","create","edit","complete","reschedule","delete"]}}}"""
        assertEquals(agent, CloudJson.decodeFromString<CapabilitiesDto>(json).toModel().agent)
        assertNull(CloudJson.decodeFromString<CapabilitiesDto>("""{"sync":{"protocol":2}}""").toModel().agent)
    }

    @Test fun signedOutNothingIsGrantable() = runBlocking {
        assertEquals(setOf(casa, lavoro), keys.observeGrantable().map { it }.first())
        val out = object : CloudSession {
            override val account: StateFlow<CloudAccount> = MutableStateFlow(CloudAccount.SignedOut)
            override suspend fun <T> authorized(call: suspend (server: String, token: String) -> CloudResult<T>): CloudResult<T> =
                CloudResult.Failed(CloudError.SessionEnded)
        }
        val signedOut = CloudApiKeyRepository(out, HttpApiKeysApi(CloudHttp(server, Dispatchers.Unconfined)), spaces, capabilities)
        assertEquals(emptySet<SpaceId>(), signedOut.observeGrantable().first())
        assertNull(signedOut.observeOffer().first())
    }
}
