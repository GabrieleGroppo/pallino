package me.pallino.data.sync.remote

import me.pallino.data.account.CloudAccount
import me.pallino.data.account.CloudError
import me.pallino.data.account.CloudResult
import me.pallino.data.account.remote.CloudSession
import me.pallino.data.spaces.SpaceSyncStore
import me.pallino.data.spaces.SyncSpacesResult
import me.pallino.data.spaces.remote.SpaceEvents
import me.pallino.data.spaces.remote.SpacesApi
import me.pallino.data.spaces.remoteIdsFor
import me.pallino.data.spaces.LocalSpaces
import me.pallino.data.sync.CapabilitiesRepository
import me.pallino.data.sync.NoteDataCodec
import me.pallino.data.sync.NoteRemoval
import me.pallino.data.sync.NoteText
import me.pallino.data.sync.NoteWrite
import me.pallino.data.sync.PendingNote
import me.pallino.data.sync.PendingTask
import me.pallino.data.sync.TaskRemoval
import me.pallino.data.sync.TaskWrite
import me.pallino.data.sync.ServerCapabilities
import kotlinx.coroutines.flow.flowOf
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import java.time.Clock
import java.time.Duration
import me.pallino.data.sync.ContentSyncRepository
import me.pallino.data.sync.ContentSyncStore
import me.pallino.data.sync.ProjectRemoval
import me.pallino.data.sync.ProjectWrite
import me.pallino.data.sync.SyncCheck
import me.pallino.data.sync.SyncRequest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

/**
 * [ContentSyncRepository] between this phone and its Pallino Cloud account: what is here ([spaces], [store]) and what
 * the account has ([api], [spacesApi], [events]), each behind its interface, as whoever [session] says is signed in;
 * [capabilities] says which protocol the account speaks (1 without it). One sync or check at a time.
 */
internal class CloudContentSyncRepository(private val session: CloudSession, private val api: SyncApi,
    private val spacesApi: SpacesApi, private val spaces: SpaceSyncStore, private val store: ContentSyncStore,
    private val events: SpaceEvents, private val capabilities: CapabilitiesRepository? = null,
    private val clock: Clock = Clock.systemUTC()) : ContentSyncRepository {
    private val lock = Mutex()
    override suspend fun revision() = store.cursor()
    /** Notes and tasks count only for a server that keeps them: against another one they would be waiting for ever. */
    override fun observePending() = combine(spaces.observePending(), store.pending(), store.notesPending(), store.tasksPending(),
        capabilities?.observeCapabilities() ?: flowOf(null)) { s, p, n, t, c -> s || p || (n && keepsNotes(c)) || (t && keepsTasks(c)) }

    private fun keepsNotes(c: ServerCapabilities?) = c != null && c.protocol >= 2 && "note" in c.kinds
    private fun keepsTasks(c: ServerCapabilities?) = keepsNotes(c) && "task" in c!!.kinds
    override fun observeRefused() = store.refused()
    override fun observeEvents() = if (session.account.value is CloudAccount.SignedIn) events.events() else emptyFlow()
    override suspend fun forgetAccount() = lock.withLock { spaces.forget() }

    /** The account as the store names it: the server and the account's immutable id (its email for old sessions). */
    private fun keyOf(who: CloudAccount.SignedIn) = "${who.server}|${who.profile.id.ifEmpty { who.profile.email }}"

    override suspend fun check(): SyncCheck = lock.withLock {
        val who = session.account.value as? CloudAccount.SignedIn ?: return@withLock SyncCheck.NotSignedIn
        // never in step with this account, or something here waits to be sent: a sync is due without asking
        if (store.account() != keyOf(who) || !store.initialized() || observePending().first()) return@withLock SyncCheck.Due
        val reached = store.cursor()
        val epoch = store.epoch()
        when (val head = session.authorized { server, token -> api.head(server, token, reached, epoch) }) {
            is CloudResult.Ok -> if (head.value == reached) SyncCheck.UpToDate else SyncCheck.Due
            is CloudResult.Failed -> when (head.error) {
                // another history (the server was restored): everything goes again, from the start
                CloudError.ResetRequired -> SyncCheck.Due.also { store.reset() }
                // what the server refuses of the question, the sync itself has to hear
                is CloudError.Rejected -> SyncCheck.Due
                else -> SyncCheck.Failed(head.error)
            }
        }
    }

    /**
     * The notes of [all] that go in one request: in order, up to [room] writes and about [budget] bytes; one bigger
     * than the budget goes alone, first.
     */
    private fun batch(all: List<PendingNote>, room: Int, budget: Long): List<PendingNote> {
        var bytes = 0L
        val out = mutableListOf<PendingNote>()
        for (n in all) {
            if (out.size >= room || (out.isNotEmpty() && bytes + n.bytes > budget)) break
            out += n
            bytes += n.bytes
        }
        return out
    }

    /**
     * The tasks of [all] that go in one request with the notes [notes]: in order (parents first), up to [room] writes and
     * about [budget] bytes, each with what it points to on the account, in the request, or before it in the batch.
     */
    private fun batchTasks(all: List<PendingTask>, notes: Set<String>, room: Int, budget: Long): List<PendingTask> {
        var bytes = 0L
        val out = mutableListOf<PendingTask>()
        val going = HashSet<String>()
        for (t in PendingTask.sendable(all, notes)) {
            if (out.size >= room || (out.isNotEmpty() && bytes + t.bytes > budget)) break
            if (t.waitsForParent != null && t.waitsForParent !in going) continue
            out += t
            going += t.id
            bytes += t.bytes
        }
        return out
    }

    /** [n] as it goes, declaring at most [noteBlobs] of its pictures (the account's limit). */
    private fun writeOf(n: PendingNote, noteBlobs: Int) = NoteWrite(n.id, n.spaceId!!, n.projectId, n.updatedAt, n.baseRevision,
        NoteDataCodec.write(n.header!!, n.raw?.let { runCatching { Json.parseToJsonElement(it) as JsonObject }.getOrNull() }),
        if (n.withText) NoteText(n.title, n.body, n.textUpdatedAt, n.textBaseRevision, n.blobs.take(noteBlobs)) else null)

    override suspend fun sync(): SyncSpacesResult = lock.withLock {
        val who = session.account.value as? CloudAccount.SignedIn ?: return@withLock SyncSpacesResult.NotSignedIn
        val key = keyOf(who)
        // A network failure must not turn off offline icon edits or settle them without sending the icon.
        val capabilitiesResult = capabilities?.capabilities()
        if (capabilitiesResult is CloudResult.Failed && capabilitiesResult.error == CloudError.Unreachable)
            return@withLock SyncSpacesResult.Failed(capabilitiesResult.error)
        val abilities = (capabilitiesResult as? CloudResult.Ok)?.value ?: ServerCapabilities()
        val protocol = abilities.protocol
        val notesToo = keepsNotes(abilities)
        val tasksToo = keepsTasks(abilities)
        // a kind new to this phone: the cursor goes back to bring it whole (for another account, after forgetting the last)
        val kinds = setOfNotNull("project", "note".takeIf { notesToo }, "task".takeIf { tasksToo })
        if (store.account() == key) store.startKinds(kinds, abilities.projectIcons)
        // a round in pages (protocol 2) goes on from where the last answer left it, with the same since
        var page: String? = null
        var roundSince = -1L
        var reset = false
        // Nothing to send: first only where this phone has reached. With nothing new that is all, one request and
        // nothing read or written here; with protocol 2 its answer is the round's first page, and is applied.
        if (store.account() == key && store.initialized() && !observePending().first()) {
            val since = store.cursor()
            when (val probe = session.authorized { server, token -> api.sync(server, token, SyncRequest(since, epoch = store.epoch())) }) {
                is CloudResult.Failed -> if (probe.error == CloudError.ResetRequired) {
                    reset = true
                    store.reset()
                } else return@withLock SyncSpacesResult.Failed(probe.error)
                is CloudResult.Ok -> {
                    val delta = probe.value
                    if (delta.revision == since && !delta.more) return@withLock SyncSpacesResult.Synced
                    if (protocol >= 2) {
                        if (session.account.value != who) return@withLock SyncSpacesResult.NotSignedIn
                        if (!store.apply(key, LocalSpaces(key, emptyList(), emptyList()), emptyList(), delta, false)) return@withLock SyncSpacesResult.Failed(CloudError.Unreachable)
                        if (!delta.more && !observePending().first()) return@withLock SyncSpacesResult.Synced
                        page = delta.page
                        roundSince = since
                    }
                }
            }
        }
        spaces.forAccount(key)
        store.startKinds(kinds, abilities.projectIcons)
        if (notesToo && abilities.blobs) store.declarePictures()
        var local = spaces.read()
        if (local.spaces.any { it.remoteId == null }) {
            when (val result = session.authorized { server, token -> spacesApi.list(server, token) }) {
                is CloudResult.Failed -> return@withLock SyncSpacesResult.Failed(result.error)
                is CloudResult.Ok -> spaces.assign(remoteIdsFor(local, result.value) { UUID.randomUUID().toString() }, result.value)
            }
        }
        var initial = !store.initialized()
        // a text changed here goes once what the account has new is here: one changed there too is joined to it first
        var asking = !initial
        // Yield after a bounded number of pages under continuously changing data; worker retries if needed.
        repeat(100) {
            if (session.account.value != who) return@withLock SyncSpacesResult.NotSignedIn
            val since = store.cursor()
            // the cursor went back (something waited for a parent): the round starts again from there
            if (since != roundSince) page = null
            local = spaces.read()
            val ids = local.spaces.associate { it.id to it.remoteId }
            val writes = abilities.limits.writes
            val pending = if (initial) emptyList() else store.prepare().filter { it.local == null || ids[it.local.space] != null }.take(writes)
            // notes after the projects they may be in, within what is left of the request
            val budget = abilities.limits.bodyBytes * 3 / 4
            val rested = if (initial || !notesToo || pending.size >= writes) emptyList() else store.prepareNotes(clock.instant().minus(TEXT_QUIET))
            val allNotes = if (asking) rested.filterNot { it.withText && it.textBaseRevision > 0 } else rested
            val notes = batch(allNotes, writes - pending.size, budget)
            // tasks after the notes they may point to (all of them gone, or going), parents before subtasks
            val allTasks = if (initial || !tasksToo || notes.size < allNotes.size || pending.size + notes.size >= writes) emptyList() else store.prepareTasks()
            val noteIds = notes.mapTo(HashSet()) { it.id }
            val tasks = batchTasks(allTasks, noteIds, writes - pending.size - notes.size, budget - notes.sumOf { it.bytes.toLong() })
            // Space removals wait until every local project, note and task movement has been sent.
            val drained = notes.size == rested.size && tasks.size == PendingTask.sendable(allTasks, noteIds).size
            val deleted = if (initial || !drained || pending.size + notes.size + tasks.size >= writes) emptyList() else local.deleted.filter { it.pending }
            val request = SyncRequest(since, page, store.epoch(),
                projects = pending.mapNotNull { p -> p.local?.let { project ->
                    val icon = project.icon.takeIf { abilities.projectIcons && (it.isEmpty() || ICON_KEY.matches(it)) }
                    ProjectWrite(p.remoteId, ids[project.space]!!, project.name, p.updatedAt, p.baseRevision, icon)
                } },
                deleted = pending.filter { it.deletedAt != null }.map { ProjectRemoval(it.remoteId, it.deletedAt!!, it.baseRevision) },
                notes = notes.filter { it.deletedAt == null }.map { writeOf(it, abilities.limits.noteBlobs) },
                deletedNotes = notes.filter { it.deletedAt != null }.map { NoteRemoval(it.id, it.deletedAt!!, it.baseRevision) },
                tasks = tasks.filter { it.deletedAt == null }.map { TaskWrite(it.id, it.spaceId!!, it.projectId, it.noteId, it.parentId, it.updatedAt, it.baseRevision, it.data!!) },
                deletedTasks = tasks.filter { it.deletedAt != null }.map { TaskRemoval(it.id, it.deletedAt!!, it.baseRevision) },
                // protocol 2 answers with every space whatever is sent: only what changed here goes
                spaces = if (protocol >= 2) local.spaces.filter { it.pending } else local.spaces, deletedSpaces = deleted)
            when (val result = session.authorized { server, token -> api.sync(server, token, request) }) {
                // another history of the account (its server was restored): once, from the start, nothing here touched
                is CloudResult.Failed -> if (result.error == CloudError.ResetRequired && !reset) {
                    reset = true
                    store.reset()
                    initial = true
                    page = null
                } else return@withLock SyncSpacesResult.Failed(result.error)
                is CloudResult.Ok -> {
                    if (session.account.value != who) return@withLock SyncSpacesResult.NotSignedIn
                    if (!store.apply(key, local.copy(deleted = deleted), pending, result.value, initial, notes, tasks)) return@withLock SyncSpacesResult.Failed(CloudError.Unreachable)
                    page = result.value.page
                    roundSince = since
                    if (!result.value.more) {
                        initial = false
                        asking = false
                        val notesLeft = notesToo && store.prepareNotes(clock.instant().minus(TEXT_QUIET)).isNotEmpty()
                        // a task that waits for a note still resting isn't left to send now
                        val tasksLeft = tasksToo && !notesLeft && PendingTask.sendable(store.prepareTasks(), emptySet()).isNotEmpty()
                        if (store.prepare().isEmpty() && spaces.read().deleted.none { it.pending } && !notesLeft && !tasksLeft) return@withLock SyncSpacesResult.Synced
                    }
                }
            }
        }
        SyncSpacesResult.Failed(CloudError.Unreachable)
    }

    private companion object {
        /** The server accepts future keys too. A malformed key from a backup must not block a project. */
        val ICON_KEY = Regex("[a-z][a-z0-9_-]{0,31}")

        /** How long a note's text rests before it goes: while it is being written, the account would get every pause. */
        val TEXT_QUIET: Duration = Duration.ofSeconds(15)
    }
}
