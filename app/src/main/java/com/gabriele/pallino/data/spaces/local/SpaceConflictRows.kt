package com.gabriele.pallino.data.spaces.local

import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.local.DataDao
import com.gabriele.pallino.data.local.MetaEntity
import com.gabriele.pallino.data.spaces.SpaceNameConflict
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import com.gabriele.pallino.data.orNullLogged

/** Where the conflicts still to decide wait, as JSON in the meta table: they outlive the process that found them. */
internal const val SPACE_CONFLICTS = "space_name_conflicts"

@Serializable
private data class ConflictRow(
    val kept: String,
    @SerialName("kept_name") val keptName: String,
    val renamed: String,
    @SerialName("renamed_name") val renamedName: String,
)

internal fun readConflicts(value: String?): List<SpaceNameConflict> =
    value?.let { runCatching { Json.decodeFromString<List<ConflictRow>>(it) }.orNullLogged("reading the space conflicts") }.orEmpty()
        .map { SpaceNameConflict(SpaceId(it.kept), it.keptName, SpaceId(it.renamed), it.renamedName) }

internal fun saveConflicts(dao: DataDao, conflicts: List<SpaceNameConflict>) {
    if (conflicts.isEmpty()) {
        dao.deleteMeta(SPACE_CONFLICTS)
    } else {
        val rows = conflicts.map { ConflictRow(it.kept.value, it.keptName, it.renamed.value, it.renamedName) }
        dao.upsertMeta(MetaEntity(SPACE_CONFLICTS, Json.encodeToString(rows)))
    }
}
