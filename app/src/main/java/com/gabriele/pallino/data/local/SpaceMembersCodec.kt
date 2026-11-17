package com.gabriele.pallino.data.local

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The members of a shared space as space_sync.members keeps them: a JSON list, written and read whole. */
object SpaceMembersCodec {
    @Serializable
    data class Row(val id: String, val name: String, val role: String)

    private val json = Json { ignoreUnknownKeys = true }

    fun write(rows: List<Row>): String = json.encodeToString(rows)

    /** What was kept; nothing for what isn't a list of members (an older or damaged value). */
    fun read(text: String): List<Row> = runCatching { json.decodeFromString<List<Row>>(text) }.getOrDefault(emptyList())
}
