package me.pallino.data.projects

import androidx.test.core.app.ApplicationProvider
import me.pallino.data.ProjectId
import me.pallino.data.SpaceId
import me.pallino.data.account.MovingClock
import me.pallino.data.local.MetaEntity
import me.pallino.data.local.PallinoDatabase
import me.pallino.data.local.RoomStore
import me.pallino.data.local.SpaceSyncEntity
import me.pallino.data.spaces.LocalSpaces
import me.pallino.data.spaces.local.RoomSpaceSyncStore
import me.pallino.data.spaces.remote.SpaceDto
import me.pallino.data.spaces.remote.SyncResponseDto
import me.pallino.data.spaces.remote.TombstoneDto
import me.pallino.data.sync.local.RoomContentSyncStore
import me.pallino.data.sync.ProjectDeletion
import me.pallino.data.sync.RemoteProject
import me.pallino.data.sync.SyncDelta
import me.pallino.data.sync.SyncOutcome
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
        SyncDelta(revision, revision, false, projects, deleted, outcomes, remoteSpaces.toRemote())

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

    @Test fun onAnOlderServerAnIconStaysOnThePhoneAndTheAccountsNameLeavesIt() = runBlocking {
        val space = setup()
        val id = data.edit { addProject(space, "Garden").id }
        assertEquals("leaf", data.edit { project(id)!!.icon })
        val sent = store.prepare()
        val p = RemoteProject(sent.single().remoteId, "remote-space", "Garden", sent.single().updatedAt, 1)
        store.apply(account, spaces.read(), sent, delta(listOf(p), outcomes = listOf(SyncOutcome(p.id, "settled", p))), false)
        assertFalse(db.data().projectSync().single().pending)
        // only a server that announced project_icons gets icon changes
        clock.advance(Duration.ofMinutes(1))
        data.edit { setProjectIcon(id, "home") }
        assertFalse(db.data().projectSync().single().pending)
        // a new name from the account keeps the icon chosen here
        val renamed = p.copy(name = "Vegetable garden", revision = 2, updatedAt = clock.instant().toString())
        store.apply(account, spaces.read(), emptyList(), delta(listOf(renamed), revision = 2), false)
        assertEquals(listOf("Vegetable garden" to "home"), data.edit { projects.map { it.name to it.icon } })
    }

    @Test fun changingTheIconDuringASyncKeepsTheLaterChoicePending() = runBlocking {
        val space = setup()
        store.startKinds(setOf("project"), projectIcons = true)
        val id = data.edit { addProject(space, "Garden").id }
        val sent = store.prepare()
        val p = RemoteProject(sent.single().remoteId, "remote-space", "Garden", sent.single().updatedAt, 1, "leaf")
        data.edit { setProjectIcon(id, "home") }
        store.apply(account, spaces.read(), sent, delta(listOf(p), outcomes = listOf(SyncOutcome(p.id, "settled", p))), false)
        assertEquals("home", store.prepare().single().local!!.icon)
        val next = store.prepare()
        val won = p.copy(icon = "star", revision = 2)
        store.apply(account, spaces.read(), next, delta(outcomes = listOf(SyncOutcome(p.id, "settled", won)), revision = 2), false)
        assertEquals("star", data.edit { project(id)!!.icon })
        assertTrue(store.prepare().isEmpty())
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

    @Test fun movingASpaceSendsTheJoiningProjectAsDeletedAndLeavesTheOneThereAlone() = runBlocking {
        val source = setup()
        val target = data.edit { addSpace("Destination", 2) }
        val moving = data.edit { addProject(source, "Common").id }
        val there = data.edit { addProject(target, "Common").id }
        val sent = store.prepare()
        val settled = sent.mapIndexed { i, s -> RemoteProject(s.remoteId, if (s.localId == moving.value) "remote-space" else "target", "Common", s.updatedAt, i + 1L) }
        data.editWithSync { _, dao -> dao.upsertSpaceSync(listOf(SpaceSyncEntity(target.value, "target", clock.instant().toString(), null, false))) }
        val snapshot = SyncResponseDto(listOf(SpaceDto("remote-space", "Personal", 1, updatedAt = clock.instant().toString()), SpaceDto("target", "Destination", 2, updatedAt = clock.instant().toString())))
        store.apply(account, spaces.read(), sent, delta(settled, outcomes = settled.map { SyncOutcome(it.id, "settled", it) }, remoteSpaces = snapshot, revision = 2), false)
        assertTrue(store.prepare().isEmpty())
        clock.advance(Duration.ofMinutes(1))
        data.edit { deleteSpace(source, target) }
        val pending = store.prepare().single()
        assertEquals(moving.value, pending.localId)
        assertNotNull(pending.deletedAt)
        assertEquals(target, data.edit { project(there)!!.space })
    }

    @Test fun aProjectTheServerJoinedToOneUnknownHereStaysWithItsTasksAndGoesNowhereNearTheTrash() = runBlocking {
        val source = setup()
        val target = data.edit { addSpace("Destination", 2) }
        data.editWithSync { _, dao -> dao.upsertSpaceSync(listOf(SpaceSyncEntity(target.value, "target", clock.instant().toString(), null, false))) }
        val id = data.edit { addProject(source, "Common").id }
        val task = data.edit { addTask(me.pallino.data.Task(me.pallino.data.TaskId(""), source, "Pay the fee", projectId = id)).id }
        val first = store.prepare().single()
        val known = RemoteProject(first.remoteId, "remote-space", "Common", first.updatedAt, 5)
        store.apply(account, spaces.read(), listOf(first), delta(listOf(known), outcomes = listOf(SyncOutcome(known.id, "settled", known)), revision = 5), false)
        clock.advance(Duration.ofMinutes(1))
        data.edit { deleteSpace(source, target) }
        val sent = store.prepare()
        val twin = RemoteProject("twin", "target", "Common", clock.instant().toString(), 8, icon = "star")
        val gone = ProjectDeletion(known.id, clock.instant().toString(), 7)
        val snapshot = SyncResponseDto(listOf(SpaceDto("target", "Destination", 2, updatedAt = clock.instant().toString())), listOf(TombstoneDto("remote-space", clock.instant().toString())))
        store.apply(account, spaces.read(), sent, delta(listOf(twin), listOf(gone), listOf(SyncOutcome(known.id, "joined", twin)), snapshot, revision = 8), false)
        assertEquals(id, data.edit { projects.single().id })
        assertEquals(id, data.edit { task(task)!!.projectId })
        assertEquals("twin", db.data().projectSync().single().remoteId)
        assertEquals("star", data.edit { project(id)!!.icon })
        assertFalse(db.data().projectSync().single().pending)
        assertTrue(data.edit { trash.none { it.projects.isNotEmpty() } })
    }

    @Test fun anotherAccountsResponseCannotAdvanceTheCursor() = runBlocking {
        setup()
        assertFalse(store.apply("https://other.test|other", spaces.read(), emptyList(), delta(), false))
        assertEquals(0L, store.cursor())
    }
}
