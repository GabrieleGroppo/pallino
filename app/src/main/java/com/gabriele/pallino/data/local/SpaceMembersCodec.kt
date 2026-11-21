package com.gabriele.pallino.data.local

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The members of a shared space as space_sync.members keeps them: a JSON list, written and read whole. Those who left
 * stay in it with the role [LEFT], for their names: a task assigned to them on the account still names their
 * membership (pallino-cloud's DATA.md, «who»), and shows with the last name known.
 */
object SpaceMembersCodec {
    @Serializable
    data class Row(val id: String, val name: String, val role: String)

    /** The role of someone who was a member and isn't any more. */
    const val LEFT = "left"

    private val json = Json { ignoreUnknownKeys = true }

    fun write(rows: List<Row>): String = json.encodeToString(rows)

    /** What was kept; nothing for what isn't a list of members (an older or damaged value). */
    fun read(text: String): List<Row> = runCatching { json.decodeFromString<List<Row>>(text) }.getOrDefault(emptyList())

    /** The members now ([members]), then those of [before] who aren't any more, as [LEFT]. */
    fun merge(before: List<Row>, members: List<Row>): List<Row> {
        val ids = members.map { it.id }.toSet()
        return members + before.filter { it.id !in ids }.map { it.copy(role = LEFT) }
    }
}
