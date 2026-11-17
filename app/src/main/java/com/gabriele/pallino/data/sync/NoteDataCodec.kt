package com.gabriele.pallino.data.sync

import com.gabriele.pallino.data.NoteType
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.time.Instant

/**
 * A note's header as `data` (pallino-cloud's DATA.md, schema 1), which the account keeps without reading it. Written
 * over what was last received, so that the fields a newer app wrote go back as they came; read tolerantly: what is
 * missing or unknown is its default, never a refused note.
 */
object NoteDataCodec {
    /** The header [header] over [raw], the `data` last received (null: none). */
    fun write(header: NoteHeaderData, raw: JsonObject?): JsonObject = JsonObject(
        (raw ?: JsonObject(emptyMap())) + mapOf(
            "schema" to JsonPrimitive(1),
            "type" to JsonPrimitive(header.type.key),
            "pinned" to JsonPrimitive(header.pinned),
            "archived" to JsonPrimitive(header.archived),
            "tags" to JsonArray(header.tags.map(::JsonPrimitive)),
            "created_at" to (header.createdAt?.let { JsonPrimitive(it.toString()) } ?: JsonNull),
        ),
    )

    fun read(data: JsonObject): NoteHeaderData = NoteHeaderData(
        type = NoteType.of((data["type"] as? JsonPrimitive)?.contentOrNull),
        pinned = (data["pinned"] as? JsonPrimitive)?.booleanOrNull ?: false,
        archived = (data["archived"] as? JsonPrimitive)?.booleanOrNull ?: false,
        tags = (data["tags"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }?.take(3) ?: emptyList(),
        createdAt = (data["created_at"] as? JsonPrimitive)?.contentOrNull?.let { runCatching { Instant.parse(it) }.getOrNull() },
    )
}

/** What of a note goes in `data`: everything of its header but where it is (space and project travel apart). */
data class NoteHeaderData(
    val type: NoteType = NoteType.Note,
    val pinned: Boolean = false,
    val archived: Boolean = false,
    val tags: List<String> = emptyList(),
    val createdAt: Instant? = null,
)
