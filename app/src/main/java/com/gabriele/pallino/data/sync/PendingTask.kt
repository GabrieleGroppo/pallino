package com.gabriele.pallino.data.sync

import kotlinx.serialization.json.JsonObject

/**
 * A task change ready to go, its ids already the account's: written ([data], with `who` as it travels), or deleted
 * ([deletedAt]). [updatedAt] and [baseRevision] are those of task_sync when it was read, which tell, when the answer
 * comes, whether it changed since.
 *
 * [waitsForNote] and [waitsForParent]: the note or the parent task it points to, when the account hasn't got it yet but
 * will (it waits to go itself). The task goes in the same request as that, or after it: sent before, the account would
 * save the link empty, and its answer would take the link from this phone too.
 */
internal data class PendingTask(
    val id: String,
    val spaceId: String?,
    val projectId: String?,
    val noteId: String?,
    val parentId: String?,
    val data: JsonObject?,
    val updatedAt: String,
    val baseRevision: Long,
    val deletedAt: String?,
    val waitsForNote: String? = null,
    val waitsForParent: String? = null,
) {
    /** About what it weighs in a request. */
    val bytes: Int get() = 300 + (data?.toString()?.length ?: 0)

    companion object {
        /**
         * Those of [all] (parents before subtasks) that can go in a request with the notes [notes]: what they point to is
         * on the account, goes in it, or is a task that goes before them.
         */
        fun sendable(all: List<PendingTask>, notes: Set<String>): List<PendingTask> {
            val going = HashSet<String>()
            return all.filter { t ->
                val ok = (t.waitsForNote == null || t.waitsForNote in notes) && (t.waitsForParent == null || t.waitsForParent in going)
                if (ok) going += t.id
                ok
            }
        }
    }
}
