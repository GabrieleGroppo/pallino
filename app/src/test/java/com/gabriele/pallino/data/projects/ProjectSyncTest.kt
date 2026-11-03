package com.gabriele.pallino.data.projects

import androidx.test.core.app.ApplicationProvider
import com.gabriele.pallino.data.ProjectId
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.account.MovingClock
import com.gabriele.pallino.data.local.MetaEntity
import com.gabriele.pallino.data.local.PallinoDatabase
import com.gabriele.pallino.data.local.RoomStore
import com.gabriele.pallino.data.local.SpaceSyncEntity
import com.gabriele.pallino.data.spaces.LocalSpaces
import com.gabriele.pallino.data.spaces.local.RoomSpaceSyncStore
import com.gabriele.pallino.data.spaces.remote.SpaceDto
import com.gabriele.pallino.data.spaces.remote.SyncResponseDto
import com.gabriele.pallino.data.spaces.remote.TombstoneDto
import com.gabriele.pallino.data.sync.local.RoomContentSyncStore
import com.gabriele.pallino.data.sync.remote.ProjectDeletion
import com.gabriele.pallino.data.sync.remote.RemoteProject
import com.gabriele.pallino.data.sync.remote.SyncDelta
import com.gabriele.pallino.data.sync.remote.SyncOutcome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Duration
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProjectSyncTest {
    private val clock = MovingClock(Instant.parse("2026-11-03T10:00:00Z"))
    private val db = PallinoDatabase.inMemory(ApplicationProvider.getApplicationContext())
    private val data = RoomStore(db, clock, Dispatchers.Unconfined).also { it.prepare() }
    private val spaces = RoomSpaceSyncStore(data, clock)
    private val store = RoomContentSyncStore(data, spaces)
    private val account = "https://example.test|user-1"
    @After fun close() = db.close()
    private suspend fun setup(): SpaceId {
        spaces.forAccount(account)
        return data.editWithSync { editor, dao ->
            val id = editor.spaces.first().id
            dao.upsertSpaceSync(listOf(SpaceSyncEntity(id.value, "remote-space", clock.instant().toString(), null, false)))
            id
        }
    }
    private fun delta(projects: List<RemoteProject> = emptyList(), deleted: List<ProjectDeletion> = emptyList(), outcomes: List<SyncOutcome> = emptyList(),
        remoteSpaces: SyncResponseDto = SyncResponseDto(listOf(SpaceDto("remote-space", "Personal", 1, updatedAt = clock.instant().toString()))), revision: Long = 1) =
        SyncDelta(revision, revision, false, projects, deleted, outcomes, remoteSpaces)

    @Test fun localChangesAreDurableAndAnUnsentDeleteIsForgotten() = runBlocking {
        val space = setup()
        val id = data.edit { addProject(space, "First").id }
        assertTrue(db.data().projectSync().single().pending)
        clock.advance(Duration.ofMinutes(1))
        data.edit { renameProject(id, "Second") }
        val sent = store.prepare().single()
        assertEquals("Second", sent.local!!.name)
        assertEquals(sent.remoteId, store.prepare().single().remoteId)
        data.edit { deleteProject(id) }
        val tombstone = store.prepare().single()
        assertNotNull(tombstone.deletedAt)
        assertEquals(sent.remoteId, tombstone.remoteId)
        val localOnly = data.edit { addProject(space, "Never sent").id }
        data.edit { deleteProject(localOnly) }
        assertEquals(1, db.data().projectSync().size)
    }

    @Test fun anEditWhileTheResponseTravelsRemainsPending() = runBlocking {
        val space = setup()
        val id = data.edit { addProject(space, "Before").id }
        val sent = store.prepare()
        clock.advance(Duration.ofMinutes(1))
        data.edit { renameProject(id, "After") }
        val p = RemoteProject(sent.single().remoteId, "remote-space", "Before", sent.single().updatedAt, 1)
        store.apply(account, spaces.read(), sent, delta(listOf(p), outcomes = listOf(SyncOutcome(p.id, "settled", p))), false)
        assertEquals("After", data.edit { project(id)!!.name })
        assertTrue(db.data().projectSync().single().pending)
        val next = store.prepare()
        val accepted = p.copy(name = "After", revision = 2, updatedAt = next.single().updatedAt)
        store.apply(account, spaces.read(), next, delta(outcomes = listOf(SyncOutcome(p.id, "settled", accepted)), revision = 2), false)
        assertFalse(db.data().projectSync().single().pending)
    }

    @Test fun firstConnectionJoinsNamesAndRemoteDeletionUsesTheTrash() = runBlocking {
        val space = setup()
        val id = data.edit { addProject(space, "Charity-dinner").id }
        val p = RemoteProject("remote-project", "remote-space", "Charity dinner", clock.instant().toString(), 1)
        store.apply(account, spaces.read(), emptyList(), delta(listOf(p)), true)
        assertEquals(id, data.edit { projects.single().id })
        assertEquals("remote-project", db.data().projectSync().single().remoteId)
        val d = ProjectDeletion(p.id, clock.instant().toString(), 2)
        store.apply(account, spaces.read(), emptyList(), delta(deleted = listOf(d), revision = 2), false)
        assertTrue(data.edit { projects.isEmpty() })
        assertTrue(data.edit { trash.any { it.projects.any { p -> p.id == id } } })
        assertFalse(db.data().projectSync().single().pending)
    }

    @Test fun movedProjectIsAppliedBeforeItsSourceSpaceDisappears() = runBlocking {
        val source = setup()
        data.edit { addSpace("Destination", 2) }
        val target = data.edit { spaces.last().id }
        data.editWithSync { _, dao -> dao.upsertSpaceSync(listOf(SpaceSyncEntity(target.value, "target", clock.instant().toString(), null, false))) }
        val id = data.edit { addProject(source, "Moving").id }
        val sent = store.prepare()
        val p = RemoteProject(sent.single().remoteId, "target", "Moving", clock.instant().toString(), 1)
        val snapshot = SyncResponseDto(listOf(SpaceDto("target", "Destination", 2, updatedAt = clock.instant().toString())),
            listOf(TombstoneDto("remote-space", clock.instant().toString())))
        store.apply(account, spaces.read(), sent, delta(listOf(p), outcomes = listOf(SyncOutcome(p.id, "settled", p)), remoteSpaces = snapshot), false)
        assertEquals(target, data.edit { project(id)!!.space })
        assertNull(data.edit { spaceOf(source) })
    }

    @Test fun anotherAccountsResponseCannotAdvanceTheCursor() = runBlocking {
        setup()
        assertFalse(store.apply("https://other.test|other", spaces.read(), emptyList(), delta(), false))
        assertEquals(0L, store.cursor())
    }
}
