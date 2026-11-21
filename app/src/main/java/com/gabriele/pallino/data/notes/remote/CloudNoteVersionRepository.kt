package com.gabriele.pallino.data.notes.remote

import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.account.CloudAccount
import com.gabriele.pallino.data.account.CloudResult
import com.gabriele.pallino.data.account.remote.CloudSession
import com.gabriele.pallino.data.notes.NoteVersion
import com.gabriele.pallino.data.notes.NoteVersionRepository
import com.gabriele.pallino.data.notes.VersionsResult
import com.gabriele.pallino.data.sync.CapabilitiesRepository
import com.gabriele.pallino.data.sync.ContentSyncRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** [NoteVersionRepository] on Pallino Cloud, as whoever [session] says is signed in; [sync] brings a restored text. */
internal class CloudNoteVersionRepository(
    private val session: CloudSession,
    private val api: VersionsApi,
    private val capabilities: CapabilitiesRepository,
    private val sync: ContentSyncRepository,
) : NoteVersionRepository {
    override fun observeAvailable(): Flow<Boolean> =
        combine(session.account, capabilities.observeCapabilities()) { a, c -> a is CloudAccount.SignedIn && c?.versions == true }

    override suspend fun versions(note: NoteId): VersionsResult<List<NoteVersion>> = asked { s, t -> api.list(s, t, note.value) }

    override suspend fun version(note: NoteId, version: String): VersionsResult<NoteVersion> = asked { s, t -> api.read(s, t, note.value, version) }

    override suspend fun restore(note: NoteId, version: String): VersionsResult<Unit> =
        when (val r = session.authorized { s, t -> api.restore(s, t, note.value, version) }) {
            is CloudResult.Failed -> VersionsResult.Failed(r.error)
            is CloudResult.Ok -> if (!r.value) VersionsResult.NotOnAccount else VersionsResult.Done(Unit).also { sync.sync() }
        }

    private suspend fun <T> asked(call: suspend (server: String, token: String) -> CloudResult<T?>): VersionsResult<T> =
        when (val r = session.authorized(call)) {
            is CloudResult.Failed -> VersionsResult.Failed(r.error)
            is CloudResult.Ok -> r.value?.let { VersionsResult.Done(it) } ?: VersionsResult.NotOnAccount
        }
}
