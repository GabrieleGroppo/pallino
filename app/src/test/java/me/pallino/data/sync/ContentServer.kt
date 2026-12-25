package me.pallino.data.sync

import me.pallino.data.remote.HttpRequest
import me.pallino.data.remote.HttpResponse
import me.pallino.data.remote.HttpTransport
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import java.time.Clock
import java.time.Instant
import java.util.UUID

/**
 * One account on a pallino-cloud of protocol 2 as API.md describes it, for the engine's tests: GET /v1/capabilities
 * (with [kinds] and [blobs]), GET /v1/spaces and POST /v1/sync for spaces, projects, notes and tasks, in one page. The
 * latest change of a record wins (its base, or else a later time); the links of a task to what isn't there, or is in
 * another space, or to a subtask, are saved empty; a note's text is decided apart from its header, and one that loses, or
 * is overwritten by who hadn't seen it, stays in [versions]; deleting a note or a task empties the links to it, with a new
 * revision. Every space has this account's membership as its owner's, and the members in [members].
 * Images: a note's outcome lists in `missing_blobs` the images its text declares that [uploaded] hasn't for its space.
 */
class ContentServer(private val clock: Clock, var kinds: List<String> = listOf("project", "note", "task"), var blobs: Boolean = false) : HttpTransport {
    val epoch = "6f0c0000-0000-4000-8000-000000000001"
    var revision = 0L
    /** Every POST /v1/sync body as it came. */
    val syncs = mutableListOf<JsonObject>()
    /** Other members of each space (by its id), besides this account. */
    val members = mutableMapOf<String, List<Pair<String, String>>>()
    /** The images each space holds (by its id), as hashes. */
    val uploaded = mutableMapOf<String, MutableSet<String>>()

    private class Rec(var body: JsonObject, var revision: Long, var updatedAt: Instant, var textRevision: Long = 0, var textAt: Instant = Instant.EPOCH)
    /** The texts of each note (by its id) that are its text no more, or never were. */
    val versions = mutableMapOf<String, MutableList<String>>()
    private data class Gone(val kind: String, val id: String, val space: String, val deletedAt: String, val revision: Long)

    val spaces = linkedMapOf<String, JsonObject>()
    private val projects = linkedMapOf<String, Rec>()
    private val notes = linkedMapOf<String, Rec>()
    private val tasks = linkedMapOf<String, Rec>()
    private val gone = mutableListOf<Gone>()

    /** Spaces this account is out of, with why (`left`, `removed`): gone from its snapshot. */
    private val lost = linkedMapOf<String, String>()

    /** This account leaves [space] (or is removed from it): the space goes from its snapshot, with [reason]. */
    fun lose(space: String, reason: String = "left") {
        lost[space] = reason
        revision++
    }

    /** Someone joins [space]: a change of the space for everyone in it, so the head moves. */
    fun addMember(space: String, membership: String, name: String) {
        members[space] = members[space].orEmpty() + (membership to name)
        revision++
    }

    fun membership(space: String): String = UUID.nameUUIDFromBytes("m-$space".toByteArray()).toString()
    fun task(id: String): JsonObject? = tasks[id]?.body
    fun tasks(): List<JsonObject> = tasks.values.map { it.body }
    fun note(id: String): JsonObject? = notes[id]?.body
    fun noteBody(id: String): String? = (notes[id]?.body?.get("text") as? JsonObject)?.str("body")
    fun spaceNamed(name: String) = spaces.values.first { it.getValue("name").jsonPrimitive.content == name }.getValue("id").jsonPrimitive.content

    /** A task written on the account by another client, as the web would: a new revision. */
    fun putTask(id: String, space: String, data: JsonObject, parent: String? = null, note: String? = null, at: Instant = clock.instant()) {
        val r = ++revision
        tasks[id] = Rec(taskBody(id, space, null, note, parent, at, data, r), r, at)
    }

    /** A task deleted on the account by another client. */
    fun deleteTask(id: String) {
        val t = tasks.remove(id) ?: return
        gone += Gone("task", id, t.body.str("space_id")!!, clock.instant().toString(), ++revision)
        tasks.values.filter { it.body.str("parent_id") == id }.forEach { relink(it, "parent_id") }
    }

    override fun send(request: HttpRequest): HttpResponse {
        val path = request.url.substringAfter("example.test")
        return when {
            path == "/v1/capabilities" -> HttpResponse(200, buildJsonObject {
                put("push_project_id", "")
                put("sync", buildJsonObject {
                    put("protocol", 2); put("kinds", JsonArray(kinds.map(::JsonPrimitive))); put("sharing", true); put("versions", true); put("blobs", blobs)
                })
            }.toString())
            path == "/v1/spaces" && request.method == "GET" -> HttpResponse(200, JsonArray(spaces.values.map(::spaceOut)).toString())
            path == "/v1/sync" -> sync(Json.parseToJsonElement(request.body!!).jsonObject)
            else -> HttpResponse(404, """{"error":{"code":"not_found","message":"not found"}}""")
        }
    }

    private fun JsonObject.str(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull
    private fun list(body: JsonObject, key: String) = (body[key] as? JsonArray)?.map { it.jsonObject }.orEmpty()

    private fun spaceOut(s: JsonObject): JsonObject {
        val id = s.str("id")!!
        return JsonObject(s + mapOf(
            "role" to JsonPrimitive("owner"), "membership_id" to JsonPrimitive(membership(id)), "owner" to JsonPrimitive("ada"), "version" to JsonPrimitive(1),
            "members" to buildJsonArray {
                add(buildJsonObject { put("id", membership(id)); put("name", "Ada"); put("role", "owner") })
                members[id].orEmpty().forEach { (m, name) -> add(buildJsonObject { put("id", m); put("name", name); put("role", "member") }) }
            },
        ))
    }

    private fun taskBody(id: String, space: String, project: String?, note: String?, parent: String?, at: Instant, data: JsonElement, revision: Long = 0) = buildJsonObject {
        put("id", id); put("space_id", space); put("project_id", project?.let(::JsonPrimitive) ?: JsonNull)
        put("note_id", note?.let(::JsonPrimitive) ?: JsonNull); put("parent_id", parent?.let(::JsonPrimitive) ?: JsonNull)
        put("updated_at", at.toString()); put("revision", revision); put("updated_by", JsonNull); put("data", data)
    }

    /** The server repairs a link: emptied, a new revision, the same updated_at. */
    private fun relink(r: Rec, field: String) {
        r.revision = ++revision
        r.body = JsonObject(r.body + mapOf(field to JsonNull, "revision" to JsonPrimitive(r.revision)))
    }

    private fun wins(old: Rec?, base: Long, at: Instant) = old == null || base == old.revision || at.isAfter(old.updatedAt)

    private fun sync(body: JsonObject): HttpResponse {
        syncs += body
        if (list(body, "tasks").isNotEmpty() && "task" !in kinds) return HttpResponse(400, """{"error":{"code":"invalid_input","message":"tasks"}}""")
        val since = body.getValue("since").jsonPrimitive.long
        val outcomes = mutableListOf<JsonObject>()
        list(body, "spaces").forEach { s -> if (spaces[s.str("id")!!] == null) revision++; spaces[s.str("id")!!] = s }
        list(body, "projects").forEach { p ->
            val id = p.str("id")!!
            val r = projects.getOrPut(id) { Rec(p, 0, Instant.EPOCH) }
            r.revision = ++revision
            r.body = buildJsonObject { put("id", id); put("space_id", p.str("space_id")); put("name", p.str("name")); put("updated_at", p.str("updated_at")); put("revision", r.revision) }
            outcomes += buildJsonObject { put("kind", "project"); put("id", id); put("code", "settled"); put("project", r.body) }
        }
        list(body, "notes").forEach { n ->
            val id = n.str("id")!!
            val at = Instant.parse(n.str("updated_at"))
            val old = notes[id]
            val text = n["text"] as? JsonObject
            if (old == null && text == null) {
                outcomes += buildJsonObject { put("kind", "note"); put("id", id); put("code", "text_required") }
                return@forEach
            }
            val oldText = old?.body?.get("text") as? JsonObject
            val words = { t: JsonObject? -> t?.str("title") to t?.str("body") }
            val textAt = text?.str("updated_at")?.let(Instant::parse)
            val seen = text != null && old != null && text.getValue("base_revision").jsonPrimitive.long == old.textRevision
            val newText = text != null && words(text) != words(oldText)
            val textWins = newText && (old == null || seen || textAt!!.isAfter(old.textAt))
            val headerWins = wins(old, n.getValue("base_revision").jsonPrimitive.long, at)
            if (newText && old != null && !seen) versions.getOrPut(id) { mutableListOf() } += (if (textWins) oldText else text)!!.str("body")!!
            if (headerWins || textWins) {
                val r = old ?: Rec(n, 0, at).also { notes[id] = it }
                r.revision = ++revision
                if (headerWins) r.updatedAt = at
                val header = if (headerWins || old == null) n else old.body
                if (textWins) {
                    r.textRevision = r.revision
                    r.textAt = textAt!!
                }
                val keptText = if (textWins) text else oldText
                r.body = buildJsonObject {
                    put("id", id); put("space_id", header.str("space_id")); put("project_id", header["project_id"] ?: JsonNull)
                    put("updated_at", r.updatedAt.toString()); put("revision", r.revision); put("updated_by", JsonNull); put("data", header.getValue("data"))
                    put("text_revision", r.textRevision)
                    keptText?.let { t -> put("text", buildJsonObject { put("title", t.str("title")); put("body", t.str("body")); put("updated_at", t.str("updated_at")); put("blobs", t["blobs"] ?: JsonArray(emptyList())) }) }
                }
            }
            val missing = (text?.get("blobs") as? JsonArray).orEmpty().map { it.jsonObject.str("file")!!.substringBefore('.') }
                .filter { it !in uploaded[n.str("space_id")].orEmpty() }
            outcomes += buildJsonObject {
                put("kind", "note"); put("id", id); put("code", "settled"); put("note", if (newText && !textWins) notes.getValue(id).body else JsonObject(notes.getValue(id).body - "text"))
                if (missing.isNotEmpty()) put("missing_blobs", JsonArray(missing.map(::JsonPrimitive)))
            }
        }
        // tasks without a parent first, then the others; links on the final state
        val sentTasks = list(body, "tasks").sortedBy { it["parent_id"] !is JsonPrimitive }
        sentTasks.forEach { t ->
            val id = t.str("id")!!
            if (t.str("space_id") in lost) {
                outcomes += buildJsonObject { put("kind", "task"); put("id", id); put("code", "invalid_space") }
                return@forEach
            }
            if (t.str("parent_id") == id) {
                outcomes += buildJsonObject { put("kind", "task"); put("id", id); put("code", "invalid"); put("reason", "parent_id") }
                return@forEach
            }
            val at = Instant.parse(t.str("updated_at"))
            val old = tasks[id]
            if (wins(old, t.getValue("base_revision").jsonPrimitive.long, at)) {
                val space = t.str("space_id")!!
                val note = t.str("note_id")?.takeIf { notes[it]?.body?.str("space_id") == space }
                val parent = t.str("parent_id")?.takeIf { p -> tasks[p]?.body?.let { it.str("space_id") == space && it.str("parent_id") == null } == true }
                val project = t.str("project_id")?.takeIf { projects[it]?.body?.str("space_id") == space }
                val r = old ?: Rec(t, 0, at).also { tasks[id] = it }
                r.revision = ++revision
                r.updatedAt = at
                r.body = taskBody(id, space, project, note, parent, at, t.getValue("data"), r.revision)
            }
            outcomes += buildJsonObject { put("kind", "task"); put("id", id); put("code", "settled"); put("task", tasks.getValue(id).body) }
        }
        list(body, "deleted").forEach { d ->
            val kind = d.str("kind") ?: "project"
            val id = d.str("id")!!
            val store = when (kind) { "note" -> notes; "task" -> tasks; else -> projects }
            val old = store.remove(id)
            if (old == null) {
                outcomes += buildJsonObject { put("kind", kind); put("id", id); put("code", "settled") }
                return@forEach
            }
            val g = Gone(kind, id, old.body.str("space_id")!!, d.str("deleted_at")!!, ++revision)
            gone += g
            if (kind == "note") tasks.values.filter { it.body.str("note_id") == id }.forEach { relink(it, "note_id") }
            if (kind == "task") tasks.values.filter { it.body.str("parent_id") == id }.forEach { relink(it, "parent_id") }
            outcomes += buildJsonObject { put("kind", kind); put("id", id); put("code", "settled"); put("deleted", goneOut(g)) }
        }
        val answer = buildJsonObject {
            put("epoch", epoch); put("revision", revision); put("until", revision); put("next_since", revision); put("more", false); put("page", "")
            put("spaces", buildJsonObject {
                put("revision", revision); put("spaces", JsonArray(spaces.filterKeys { it !in lost }.values.map(::spaceOut)))
                put("deleted", JsonArray(lost.map { (id, reason) -> buildJsonObject { put("id", id); put("deleted_at", clock.instant().toString()); put("reason", reason) } }))
                put("rejected", JsonArray(emptyList()))
            })
            put("projects", JsonArray(projects.values.filter { it.revision > since }.map { it.body }))
            put("notes", JsonArray(notes.values.filter { it.revision > since }.map { r -> if (r.textRevision > since) r.body else JsonObject(r.body - "text") }))
            val newTasks = tasks.values.filter { it.revision > since }.sortedWith(compareBy({ it.body["parent_id"] is JsonPrimitive }, { it.revision }))
            put("tasks", JsonArray(newTasks.map { it.body }))
            put("deleted", JsonArray(if (since == 0L) emptyList() else gone.filter { it.revision > since }.map(::goneOut)))
            put("outcomes", JsonArray(outcomes))
        }
        answers += answer
        return HttpResponse(200, answer.toString())
    }

    /** Every answer to POST /v1/sync. */
    val answers = mutableListOf<JsonObject>()

    private fun goneOut(g: Gone) = buildJsonObject {
        put("kind", g.kind); put("id", g.id); put("space_id", g.space); put("deleted_at", g.deletedAt); put("revision", g.revision)
    }
}
