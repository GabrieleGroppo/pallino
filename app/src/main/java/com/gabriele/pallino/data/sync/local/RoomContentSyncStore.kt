package com.gabriele.pallino.data.sync.local

import com.gabriele.pallino.data.ProjectId
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.local.MetaEntity
import com.gabriele.pallino.data.local.ProjectSyncEntity
import com.gabriele.pallino.data.local.RoomStore
import com.gabriele.pallino.data.projects.PendingProject
import com.gabriele.pallino.data.sameProjectName
import com.gabriele.pallino.data.spaces.LocalSpaces
import com.gabriele.pallino.data.spaces.local.RoomSpaceSyncStore
import com.gabriele.pallino.data.sync.ContentSyncStore
import com.gabriele.pallino.data.sync.RefusedProject
import com.gabriele.pallino.data.sync.ProjectDeletion
import com.gabriele.pallino.data.sync.RemoteProject
import com.gabriele.pallino.data.sync.SyncDelta
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.util.UUID

/**
 * [ContentSyncStore] in the Room database: project_sync and the cursor in meta, written in the same transaction as
 * the projects and the spaces (through [spaces], the Room store of the same database) the app's rules change.
 */
internal class RoomContentSyncStore(private val data: RoomStore, private val spaces: RoomSpaceSyncStore) : ContentSyncStore {
    override fun pending() = data.observeProjectsToSync()
    override fun refused() = data.observeRefusedProjects().map { rows -> rows.map { RefusedProject(it.name, it.reason) } }
    override suspend fun account() = data.meta(ACCOUNT)[ACCOUNT]
    override suspend fun cursor() = data.meta(CURSOR)[CURSOR]?.toLong() ?: 0L
    override suspend fun initialized() = data.meta(INITIALIZED)[INITIALIZED] == "1"
    override suspend fun epoch() = data.meta(EPOCH)[EPOCH]
    override suspend fun reset() = data.editWithSync { _, dao ->
        dao.deleteMeta(CURSOR)
        dao.deleteMeta(INITIALIZED)
        dao.deleteMeta(EPOCH)
        dao.sendAllProjectsAgain()
        dao.sendAllSpacesAgain()
    }
    override suspend fun prepare(): List<PendingProject> = data.editWithSync { editor, dao ->
        val rows = dao.projectSync().associateBy { it.projectId }
        val fresh = editor.projects.filter { rows[it.id.value]?.remoteId == null }.map { p ->
            val old = rows[p.id.value]
            old?.copy(remoteId = UUID.randomUUID().toString()) ?: ProjectSyncEntity(p.id.value, UUID.randomUUID().toString(), Instant.EPOCH.toString(), null)
        }
        dao.upsertProjectSync(fresh)
        val live = editor.projects.associateBy { it.id.value }
        dao.projectSync().filter { it.pending }.map { PendingProject(live[it.projectId], it.projectId, it.remoteId!!, it.updatedAt, it.deletedAt, it.baseRevision) }
    }

    override suspend fun apply(account: String, sentSpaces: LocalSpaces, sent: List<PendingProject>, delta: SyncDelta, initial: Boolean): Boolean = data.editWithSync { editor, dao ->
        if (dao.meta("cloud_account") != account) return@editWithSync false
        val remoteSpaces = delta.spaces
        // Create/update parents first, but keep deleted spaces until their moved projects have been applied.
        spaces.applyTo(editor, dao, sentSpaces, remoteSpaces.copy(deleted = emptyList()), remove = false)
        val spaceIds = dao.spaceSync().filter { it.deletedAt == null }.associate { it.remoteId to SpaceId(it.spaceId) }
        val sentById = sent.associateBy { it.remoteId }
        var blocked: Long? = null
        fun unchanged(row: ProjectSyncEntity): Boolean = sentById[row.remoteId]?.let {
            it.updatedAt == row.updatedAt && it.deletedAt == row.deletedAt && it.local == editor.projects.firstOrNull { p -> p.id.value == row.projectId }
        } == true
        fun take(p: RemoteProject, requestedId: String? = null) {
            val all = dao.projectSync()
            val row = all.firstOrNull { it.remoteId == p.id } ?: all.firstOrNull { requestedId != null && it.remoteId == requestedId }
            if (row != null && row.baseRevision > p.revision) return
            val parent = spaceIds[p.spaceId]
            if (parent == null || editor.spaceOf(parent) == null) {
                if (dao.spaceSync().none { it.remoteId == p.spaceId && it.deletedAt != null }) blocked = minOf(blocked ?: p.revision, p.revision)
                return
            }
            if (row?.pending == true && !unchanged(row)) return
            val same = editor.projects.firstOrNull { it.space == parent && sameProjectName(it.name, p.name) }
            val id = row?.projectId?.let(::ProjectId) ?: same?.id ?: ProjectId(p.id)
            val joins = listOfNotNull(same?.id).toSet()
            editor.takeProject(id, parent, p.name, joins)
            val obsolete = all.filter { it.projectId != id.value && (it.remoteId == p.id || it.projectId in joins.map { x -> x.value }) }.map { it.projectId }
            dao.deleteProjectSync(obsolete)
            dao.upsertProjectSync(listOf(ProjectSyncEntity(id.value, p.id, p.updatedAt, null, p.revision, false)))
        }
        fun remove(d: ProjectDeletion, requestedId: String? = null) {
            val row = dao.projectSync().firstOrNull { it.remoteId == d.id || (requestedId != null && it.remoteId == requestedId) } ?: return
            if (row.baseRevision > d.revision || (row.pending && !unchanged(row))) return
            editor.deleteProject(ProjectId(row.projectId))
            dao.upsertProjectSync(listOf(row.copy(remoteId = d.id, deletedAt = d.deletedAt, baseRevision = d.revision, pending = false)))
        }
        // Acks settle only sent versions. Pull pages may contain an older version of the same row.
        delta.outcomes.forEach { o ->
            when {
                o.project != null -> take(o.project, o.id)
                o.deleted != null -> remove(o.deleted, o.id)
                o.code == "settled" -> {
                    val row = dao.projectSync().firstOrNull { it.remoteId == o.id }
                    if (row != null && unchanged(row) && row.deletedAt != null) dao.upsertProjectSync(listOf(row.copy(pending = false)))
                }
                // refused as it is: not sent again until it changes (RoomPersistence clears the mark then)
                o.code == "invalid" -> {
                    val row = dao.projectSync().firstOrNull { it.remoteId == o.id }
                    if (row != null && unchanged(row)) dao.upsertProjectSync(listOf(row.copy(pending = false, error = o.reason ?: "invalid")))
                }
                o.code == "foreign_id" -> {
                    val row = dao.projectSync().firstOrNull { it.remoteId == o.id }
                    if (row != null && unchanged(row)) {
                        if (row.deletedAt != null) dao.deleteProjectSync(listOf(row.projectId))
                        else dao.upsertProjectSync(listOf(row.copy(remoteId = null, baseRevision = 0)))
                    }
                }
                o.code == "invalid_space" -> {
                    val sentProject = sentById[o.id]
                    val parentRemote = dao.spaceSync().firstOrNull { it.spaceId == sentProject?.local?.space?.value }?.remoteId
                    val row = dao.projectSync().firstOrNull { it.remoteId == o.id }
                    if (row != null && remoteSpaces.deleted.any { it.id == parentRemote } && unchanged(row)) {
                        editor.deleteProject(ProjectId(row.projectId))
                        dao.upsertProjectSync(listOf(row.copy(deletedAt = remoteSpaces.deleted.first { it.id == parentRemote }.deletedAt.toString(), pending = false)))
                    } else blocked = minOf(blocked ?: delta.nextSince, delta.nextSince)
                }
            }
        }
        delta.projects.forEach { take(it) }
        delta.deleted.forEach { remove(it) }
        if (!delta.more && blocked == null) spaces.applyTo(editor, dao, sentSpaces, remoteSpaces)
        val next = blocked?.let { minOf(delta.nextSince, (it - 1).coerceAtLeast(0)) } ?: delta.nextSince
        dao.upsertMeta(MetaEntity(CURSOR, next.toString()))
        delta.epoch?.let { if (dao.meta(EPOCH) != it) dao.upsertMeta(MetaEntity(EPOCH, it)) }
        if (initial && !delta.more && blocked == null) dao.upsertMeta(MetaEntity(INITIALIZED, "1"))
        blocked == null
    }

    companion object {
        /** In meta: the revision reached, whether the first sync finished, the history they belong to. */
        const val CURSOR = "sync_revision"
        const val INITIALIZED = "sync_initialized"
        const val EPOCH = "sync_epoch"
        /** The account ("server|id") the ids in space_sync and project_sync are of (RoomSpaceSyncStore sets it). */
        const val ACCOUNT = "cloud_account"
    }
}
