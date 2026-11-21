package com.gabriele.pallino.data.spaces.local

import com.gabriele.pallino.data.DataEditor
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.local.DataDao
import com.gabriele.pallino.data.local.MetaEntity
import com.gabriele.pallino.data.local.RoomStore
import com.gabriele.pallino.data.local.SpaceMembersCodec
import com.gabriele.pallino.data.local.SpaceSyncEntity
import com.gabriele.pallino.data.spaces.LocalDeletion
import com.gabriele.pallino.data.spaces.LocalSpace
import com.gabriele.pallino.data.spaces.LocalSpaces
import com.gabriele.pallino.data.spaces.RemoteSpace
import com.gabriele.pallino.data.spaces.RemoteSpaces
import com.gabriele.pallino.data.spaces.SpaceNameConflict
import com.gabriele.pallino.data.spaces.SpaceSyncStep
import com.gabriele.pallino.data.spaces.SpaceSyncStore
import com.gabriele.pallino.data.spaces.mergePlan
import kotlinx.coroutines.flow.Flow
import java.time.Clock
import java.time.Instant
import java.util.UUID

/**
 * [SpaceSyncStore] in the Room database: the spaces themselves (what the app's rules keep) and space_sync, this phone's
 * view of them on its account. Each operation is one transaction.
 */
internal class RoomSpaceSyncStore(
    private val data: RoomStore,
    private val clock: Clock = Clock.systemUTC(),
    private val newId: () -> String = { UUID.randomUUID().toString() },
) : SpaceSyncStore {
    override fun observePending(): Flow<Boolean> = data.observeSpacesToSync()

    override suspend fun forAccount(account: String) = data.editWithSync { _, dao ->
        if (dao.meta(ACCOUNT) != account) {
            dao.clearProjectSync()
            dao.clearNoteSync()
            dao.clearTaskSync()
            dao.clearBlobSync()
            dao.deleteMeta("sync_pictures")
            dao.deleteMeta("sync_kinds")
            dao.deleteMeta("sync_revision")
            dao.deleteMeta("sync_initialized")
            dao.deleteMeta("sync_epoch")
            dao.deleteSpaceTombstones()
            dao.forgetRemoteSpaces()
            dao.deleteMeta(SPACE_CONFLICTS)
            dao.upsertMeta(MetaEntity(ACCOUNT, account))
        }
    }

    override suspend fun forget() = data.editWithSync { _, dao ->
        dao.clearSpaceSync()
        dao.clearProjectSync()
        dao.clearNoteSync()
        dao.clearTaskSync()
        dao.clearBlobSync()
        dao.deleteMeta("sync_pictures")
        dao.deleteMeta("sync_kinds")
        dao.deleteMeta("sync_revision")
        dao.deleteMeta("sync_initialized")
        dao.deleteMeta("sync_epoch")
        dao.deleteMeta(ACCOUNT)
        dao.deleteMeta(SPACE_CONFLICTS)
    }

    override suspend fun read(): LocalSpaces = data.editWithSync { editor, dao -> localOf(editor, dao) }

    override suspend fun assign(ids: Map<SpaceId, String>, account: List<RemoteSpace>) = data.editWithSync { editor, dao ->
        val rows = dao.spaceSync().associateBy { it.spaceId }
        val there = account.map { it.id }.toSet()
        val local = localOf(editor, dao).spaces.associateBy { it.id }
        dao.upsertSpaceSync(
            ids.mapNotNull { (id, remote) ->
                val row = rows[id.value] ?: SpaceSyncEntity(id.value, null, Instant.EPOCH.toString(), null, pending = true)
                val joins = remote in there && local[id]?.empty == true
                row.takeIf { it.remoteId == null }?.copy(remoteId = remote, updatedAt = if (joins) Instant.EPOCH.toString() else row.updatedAt)
            },
        )
    }

    override suspend fun apply(sent: LocalSpaces, remote: RemoteSpaces) = data.editWithSync { editor, dao ->
        applyTo(editor, dao, sent, remote)
    }

    /** [apply] inside a transaction that is already open: the content sync applies spaces and projects in one. */
    fun applyTo(editor: DataEditor, dao: DataDao, sent: LocalSpaces, remote: RemoteSpaces, remove: Boolean = true) {
        val now = localOf(editor, dao)
        val steps = mergePlan(now, sent, remote) { id -> editor.spaceOf(id) == null && now.deleted.none { it.id == id } }.filter { remove || it !is SpaceSyncStep.Remove }
        // the app's rules first: what they change, the save marks as changed here; then the marks are set right
        val kept = mutableSetOf<SpaceId>()
        val takes = steps.filterIsInstance<SpaceSyncStep.Take>()
        fun take(step: SpaceSyncStep.Take) = editor.takeSpace(step.id, step.name, step.remote.palette, step.remote.prompt)
        takes.forEach(::take)
        // the last space can't go: it stays, and goes back to the account
        steps.filterIsInstance<SpaceSyncStep.Remove>().forEach { step -> if (step.lostAccess) lose(editor, dao, step.id) else if (!editor.deleteSpace(step.id, null)) kept += step.id }
        // a name that another space only left in this answer (two swapped, one renamed and a new one with its old name)
        // looked taken: it's free by now, and nothing here should keep a number the account didn't ask for
        takes.filter { editor.spaceOf(it.id)?.name != it.name }.forEach(::take)
        val rows = dao.spaceSync().associateBy { it.spaceId }
        val forgotten = mutableListOf<String>()
        val written = steps.mapNotNull { step ->
            when (step) {
                is SpaceSyncStep.Forget -> {
                    val row = rows[step.id.value]
                    // a new id at once: its own is what the account just refused, and would be chosen again
                    if (row?.deletedAt != null) { forgotten += step.id.value; null } else row?.copy(remoteId = newId(), pending = true)
                }
                is SpaceSyncStep.Take -> {
                    // a name only this phone uses: a space another account shares is the owner's to rename
                    val renamed = step.name != step.remote.name && step.remote.owned
                    // after the account's change even with this clock behind, or the account would keep the old name
                    val at = if (renamed) maxOf(clock.instant(), step.remote.updatedAt.plusMillis(1)) else step.remote.updatedAt
                    SpaceSyncEntity(step.id.value, step.remote.id, at.toString(), null, pending = renamed)
                }
                is SpaceSyncStep.Settle -> rows[step.id.value]?.copy(updatedAt = step.updatedAt.toString(), pending = false)
                is SpaceSyncStep.Remove -> if (step.id in kept) {
                    rows[step.id.value]?.copy(updatedAt = clock.instant().toString(), deletedAt = null, pending = true)
                } else {
                    SpaceSyncEntity(step.id.value, step.remoteId, rows[step.id.value]?.updatedAt ?: Instant.EPOCH.toString(),
                        step.deletedAt.toString(), pending = false)
                }
                is SpaceSyncStep.Acknowledge -> rows[step.id.value]?.copy(pending = false)
            }
        }
        // ids on the account are unique here: the ones let go first
        dao.deleteSpaceSync(forgotten)
        dao.upsertSpaceSync(written.filter { it.remoteId == null })
        dao.upsertSpaceSync(written.filter { it.remoteId != null })
        rememberSharing(dao, remote)
        // the others in a shared space are people of it, to give its tasks to (pallino-cloud's DATA.md, «who»)
        editor.knowPeople(dao.spaceSync().filter { it.deletedAt == null && it.remoteId != null }.associate { row ->
            SpaceId(row.spaceId) to SpaceMembersCodec.read(row.members).filter { it.role != SpaceMembersCodec.LEFT && it.id != row.membershipId }.map { it.name }
        })
        rememberConflicts(editor, dao, takes)
    }

    /**
     * This account is out of shared space [id] (removed by its owner, or it left): the space and what in it is on the
     * account go from here without the trash, and nothing about them is sent. What is only on this phone (tasks and
     * notes that never reached the account) goes to the trash with the space instead, as no one else has it. When it is
     * the last space here, an empty Personal is made first.
     */
    private fun lose(editor: DataEditor, dao: DataDao, id: SpaceId) {
        if (editor.spaceOf(id) == null) return
        val projects = editor.projects.filter { it.space == id }.map { it.id.value }
        val notes = editor.notes.filter { it.space == id }.map { it.id.value }
        val tasks = editor.tasks.filter { it.space == id }.map { it.id.value }
        val onAccount = notes.chunked(500).flatMap { dao.noteSync(it) }.filter { it.onAccount && it.deletedAt == null }.map { it.noteId }.toSet()
        val tasksOnAccount = tasks.chunked(500).flatMap { dao.taskSync(it) }.filter { it.onAccount && it.deletedAt == null }.map { it.taskId }.toSet()
        // notes and tasks that never went (or a server that doesn't keep them)
        val onlyHere = tasks.any { it !in tasksOnAccount } || notes.any { it !in onAccount }
        if (editor.spaces.size <= 1) editor.addSpace("Personal", 0)
        editor.deleteSpace(id, null, toTrash = onlyHere)
        // the account's projects, notes and tasks: nothing to tell it of them
        dao.deleteProjectSync(projects)
        notes.chunked(500).forEach { dao.deleteNoteSync(it) }
        tasks.chunked(500).forEach { dao.deleteTaskSync(it) }
    }

    /**
     * How the account shares each space here, as it said in [remote]: role, membership, owner and members, kept for
     * the screens (SharingRepository) and for the sync's own rules. Written only where it changed.
     */
    private fun rememberSharing(dao: DataDao, remote: RemoteSpaces) {
        val byRemote = remote.spaces.associateBy { it.id }
        val changed = dao.spaceSync().filter { it.remoteId != null && it.deletedAt == null }.mapNotNull { row ->
            val r = byRemote[row.remoteId] ?: return@mapNotNull null
            // those who left stay, with their last name, for the tasks still assigned to them
            val members = r.sharing?.members?.let { m ->
                SpaceMembersCodec.write(SpaceMembersCodec.merge(SpaceMembersCodec.read(row.members), m.map { SpaceMembersCodec.Row(it.id, it.name, it.role) }))
            } ?: row.members
            val updated = row.copy(role = if (r.owned) "owner" else "member", membershipId = r.sharing?.membershipId ?: row.membershipId,
                owner = r.sharing?.owner ?: row.owner, members = members)
            updated.takeIf { it != row }
        }
        if (changed.isNotEmpty()) dao.upsertSpaceSync(changed)
    }

    /** The spaces that had to take a number: the user decides what becomes of them (see SpaceConflictRepository). */
    private fun rememberConflicts(editor: DataEditor, dao: DataDao, takes: List<SpaceSyncStep.Take>) {
        val twins = takes.filter { it.twinOf != null }
        if (twins.isEmpty()) return
        val live = dao.spaceSync().filter { it.remoteId != null && it.deletedAt == null }.associate { it.remoteId to SpaceId(it.spaceId) }
        val found = twins.mapNotNull { take ->
            val kept = editor.spaceOf(live[take.twinOf]) ?: return@mapNotNull null
            val renamed = editor.spaceOf(take.id) ?: return@mapNotNull null
            SpaceNameConflict(kept.id, kept.name, renamed.id, renamed.name)
        }
        val known = readConflicts(dao.meta(SPACE_CONFLICTS)).filter { old -> found.none { it.renamed == old.renamed } }
        saveConflicts(dao, known + found)
    }

    private fun localOf(editor: DataEditor, dao: DataDao): LocalSpaces {
        val rows = dao.spaceSync().associateBy { it.spaceId }
        val spaces = editor.spaces.map { s ->
            val row = rows[s.id.value]
            // a space from before the sync: when it last changed isn't known, so the account's change wins
            val empty = editor.spaceIsEmpty(s.id) && editor.projects.none { it.space == s.id } && s.people.isEmpty() && s.prompt.isBlank()
            LocalSpace(s.id, s.name, s.palette, s.prompt, row?.remoteId, row?.updatedAt?.let(Instant::parse) ?: Instant.EPOCH, empty,
                pending = row?.pending ?: true)
        }
        val live = editor.spaces.map { it.id.value }.toSet()
        val deleted = rows.values.filter { it.deletedAt != null && it.remoteId != null && it.spaceId !in live }
            .map { LocalDeletion(SpaceId(it.spaceId), it.remoteId!!, Instant.parse(it.deletedAt!!), it.pending) }
        return LocalSpaces(dao.meta(ACCOUNT), spaces, deleted)
    }

    private companion object {
        /** The account the ids in space_sync are of. */
        const val ACCOUNT = "cloud_account"
    }
}
