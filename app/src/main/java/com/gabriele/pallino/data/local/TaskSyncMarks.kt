package com.gabriele.pallino.data.local

/**
 * The marks a change to the tasks leaves for the sync, written in the same transaction as the change by
 * [RoomPersistence.saveTasks]: the sync's own writes of a page ([TaskRowsWriter]) leave none. [before] and [after] are
 * a task's rows before and after (null: not there); a task only moved in its list isn't a change, as the order of the
 * tasks stays on each phone.
 */
internal object TaskSyncMarks {
    fun mark(dao: DataDao, changes: List<Pair<TaskRows?, TaskRows?>>, now: String) {
        if (changes.isEmpty()) return
        val ids = changes.mapNotNull { (b, a) -> (a ?: b)?.task?.id }
        val rows = ids.chunked(500).flatMap { dao.taskSync(it) }.associateBy { it.taskId }
        val gone = mutableListOf<String>()
        val written = changes.mapNotNull { (before, after) ->
            val id = (after ?: before)?.task?.id ?: return@mapNotNull null
            val row = rows[id]
            when {
                // what the account never had needs no word
                after == null -> if (row?.onAccount == true) row.copy(deletedAt = now, pending = true, error = null) else {
                    if (row != null) gone += id
                    null
                }
                // new, or back from the trash (from the revision of its deletion, which brings it back on the account)
                before == null || row == null || row.deletedAt != null ->
                    (row ?: TaskSyncEntity(id, updatedAt = now)).copy(updatedAt = now, deletedAt = null, pending = true, error = null)
                before.content() == after.content() -> null
                // changed: what the account refused may be right now
                else -> row.copy(updatedAt = now, pending = true, error = null)
            }
        }
        if (gone.isNotEmpty()) gone.chunked(500).forEach { dao.deleteTaskSync(it) }
        if (written.isNotEmpty()) dao.upsertTaskSync(written)
    }
}
