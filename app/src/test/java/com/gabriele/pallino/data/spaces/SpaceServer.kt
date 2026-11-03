package com.gabriele.pallino.data.spaces

import com.gabriele.pallino.data.remote.HttpRequest
import com.gabriele.pallino.data.remote.HttpResponse
import com.gabriele.pallino.data.remote.HttpTransport
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.Json
import java.io.IOException
import java.time.Clock
import java.time.Instant

/**
 * One account's spaces as pallino-cloud keeps them (GET /v1/spaces, POST /v1/spaces/sync), for any bearer token: for
 * each space the latest change wins, deletions leave a tombstone, times ahead of [clock] count as now, ids in
 * [foreign] are another account's. [down] makes it unreachable; [beforeAnswer] runs while an answer travels.
 */
class SpaceServer(private val clock: Clock) : HttpTransport {
    data class Stored(val name: String, val palette: Int, val prompt: String, val updatedAt: Instant, val version: Long = 1)

    val spaces = linkedMapOf<String, Stored>()
    val tombstones = mutableMapOf<String, Instant>()
    val foreign = mutableSetOf<String>()
    val requests = mutableListOf<HttpRequest>()
    var down = false
    var beforeAnswer: (() -> Unit)? = null
    /** How many times a sync changed something. */
    var writes = 0

    fun named(name: String) = spaces.entries.single { it.value.name == name }

    override fun send(request: HttpRequest): HttpResponse {
        if (down) throw IOException("connection refused")
        requests += request
        val path = request.url.substringAfter("8080")
        val answer = when {
            path == "/v1/spaces" && request.method == "GET" -> HttpResponse(200, buildJsonArray { spaces.forEach { (id, s) -> add(json(id, s)) } }.toString())
            path == "/v1/spaces/sync" && request.method == "POST" -> sync(Json.parseToJsonElement(request.body!!).jsonObject)
            else -> HttpResponse(404, """{"error":{"code":"not_found","message":"not found"}}""")
        }
        beforeAnswer?.let { beforeAnswer = null; it() }
        return answer
    }

    private fun sync(body: JsonObject): HttpResponse {
        val now = clock.instant()
        fun clamp(t: Instant) = if (t.isAfter(now)) now else t
        val rejected = mutableListOf<String>()
        body.getValue("deleted").jsonArray.map { it.jsonObject }.forEach { d ->
            val id = d.getValue("id").jsonPrimitive.content
            val at = clamp(Instant.parse(d.getValue("deleted_at").jsonPrimitive.content))
            val live = spaces[id]
            when {
                id in foreign -> rejected += id
                live != null && !at.isBefore(live.updatedAt) -> { spaces.remove(id); tombstones[id] = maxOf(at, tombstones[id] ?: at); writes++ }
                id in tombstones -> tombstones[id] = maxOf(at, tombstones.getValue(id))
            }
        }
        body.getValue("spaces").jsonArray.map { it.jsonObject }.forEach { s ->
            val id = s.getValue("id").jsonPrimitive.content
            val got = Stored(s.getValue("name").jsonPrimitive.content, s.getValue("palette").jsonPrimitive.int,
                s.getValue("prompt").jsonPrimitive.content, clamp(Instant.parse(s.getValue("updated_at").jsonPrimitive.content)))
            val live = spaces[id]
            val deleted = tombstones[id]
            when {
                id in foreign -> rejected += id
                live != null -> if (got.updatedAt.isAfter(live.updatedAt)) {
                    val same = live.name == got.name && live.palette == got.palette && live.prompt == got.prompt
                    spaces[id] = if (same) live.copy(updatedAt = got.updatedAt) else got.copy(version = live.version + 1)
                    if (!same) writes++
                }
                deleted != null -> if (got.updatedAt.isAfter(deleted)) { tombstones.remove(id); spaces[id] = got; writes++ }
                else -> { spaces[id] = got; writes++ }
            }
        }
        val answer = buildJsonObject {
            put("spaces", buildJsonArray { spaces.forEach { (id, s) -> add(json(id, s)) } })
            put("deleted", buildJsonArray { tombstones.forEach { (id, at) -> add(buildJsonObject { put("id", id); put("deleted_at", at.toString()) }) } })
            put("rejected", buildJsonArray { rejected.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
        }
        return HttpResponse(200, answer.toString())
    }

    private fun json(id: String, s: Stored) = buildJsonObject {
        put("id", id); put("name", s.name); put("palette", s.palette); put("prompt", s.prompt); put("version", s.version)
        put("role", "owner"); put("membership_id", "m-$id"); put("updated_at", s.updatedAt.toString())
    }
}
