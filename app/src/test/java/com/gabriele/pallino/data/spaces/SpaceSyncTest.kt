package com.gabriele.pallino.data.spaces

import androidx.test.core.app.ApplicationProvider
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.account.CloudError
import com.gabriele.pallino.data.account.CloudProfile
import com.gabriele.pallino.data.account.MemoryVault
import com.gabriele.pallino.data.account.MovingClock
import com.gabriele.pallino.data.account.local.SavedSession
import com.gabriele.pallino.data.account.remote.CloudApi
import com.gabriele.pallino.data.account.remote.CloudSession
import com.gabriele.pallino.data.local.PallinoDatabase
import com.gabriele.pallino.data.local.RoomStore
import com.gabriele.pallino.data.remote.CloudHttp
import com.gabriele.pallino.data.spaces.local.RoomSpaceRepository
import com.gabriele.pallino.data.spaces.local.RoomSpaceSyncStore
import com.gabriele.pallino.data.spaces.remote.CloudSpaceSyncRepository
import com.gabriele.pallino.data.spaces.remote.SpacesApi
import com.gabriele.pallino.data.transfer.local.RoomTransferRepository
import com.gabriele.pallino.data.trash.local.RoomTrashRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Duration
import java.time.Instant

/** The spaces here and on a Pallino Cloud account that answers as pallino-cloud does, through Room in memory. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SpaceSyncTest {
    private val clock = MovingClock(Instant.parse("2026-11-03T10:00:00Z"))
    private val db = PallinoDatabase.inMemory(ApplicationProvider.getApplicationContext())
    private val data = RoomStore(db, clock, Dispatchers.Unconfined).also { it.prepare() }
    private val spaces = RoomSpaceRepository(data)
    private val trash = RoomTrashRepository(data)
    private val server = SpaceServer(clock)
    private val far = Instant.parse("2027-01-01T00:00:00Z")
    private val ids = ArrayDeque<String>()

    private fun syncFor(server: SpaceServer, email: String = "ada@example.com"): CloudSpaceSyncRepository {
        val http = CloudHttp(server, Dispatchers.Unconfined)
        val vault = MemoryVault(SavedSession(ADDRESS, CloudProfile(email, "Ada", "Lovelace"), "a", far, "r", far))
        val session = CloudSession(CloudApi(http), vault, clock)
        return CloudSpaceSyncRepository(session, SpacesApi(http), RoomSpaceSyncStore(data, clock)) {
            ids.removeFirstOrNull() ?: java.util.UUID.randomUUID().toString()
        }
    }

    private val sync = syncFor(server)

    @After fun close() = db.close()

    private suspend fun here(): List<Space> = spaces.observeSpaces().first()
    private suspend fun space(name: String) = here().single { it.name == name }
    private suspend fun pending() = sync.observePending().first()
    private fun later(minutes: Long = 1) = clock.advance(Duration.ofMinutes(minutes))

    /** The account already has Personal and Work from another phone; here Personal (new) and Uni. */
    private suspend fun twoPhones() {
        server.spaces[PERSONAL] = SpaceServer.Stored("Personal", 4, "", Instant.parse("2026-11-01T09:00:00Z"))
        server.spaces[WORK] = SpaceServer.Stored("Work", 2, "office", Instant.parse("2026-11-02T09:00:00Z"))
        spaces.add("Uni", 3)
    }

    @Test fun theFirstSyncTakesWhatIsHereToTheAccountAndJoinsTheSameName() = runBlocking {
        twoPhones()
        assertTrue(pending())
        assertEquals(SyncSpacesResult.Synced, sync.sync())
        assertEquals(listOf("Personal", "Uni", "Work"), here().map { it.name })
        assertEquals(setOf("Personal", "Uni", "Work"), server.spaces.values.map { it.name }.toSet())
        // one Personal, the account's: its colour is the latest change, the one made here
        assertEquals(1, server.spaces.values.count { it.name == "Personal" })
        assertEquals(1, server.spaces.getValue(PERSONAL).palette)
        assertEquals("office", space("Work").prompt)
        assertFalse(pending())
        assertEquals(1, server.requests.count { it.method == "GET" })
    }

    @Test fun changesGoBothWaysAndTheLatestWins() = runBlocking {
        twoPhones()
        sync.sync()
        later()
        spaces.update(space("Uni").copy(name = "University"))
        assertTrue(pending())
        sync.sync()
        assertEquals("University", server.named("University").value.name)
        // changed on the other phone later than here: the account's wins
        spaces.update(space("Work").copy(name = "Job"))
        later()
        server.spaces[WORK] = server.spaces.getValue(WORK).copy(name = "Office", updatedAt = clock.instant())
        sync.sync()
        assertEquals("Office", space("Office").name)
        assertEquals("Office", server.spaces.getValue(WORK).name)
        // changed there first, then here: this phone's wins
        server.spaces[WORK] = server.spaces.getValue(WORK).copy(name = "Studio", updatedAt = clock.instant())
        later()
        spaces.update(space("Office").copy(palette = 6))
        sync.sync()
        assertEquals(listOf("Office", 6), server.spaces.getValue(WORK).let { listOf(it.name, it.palette) })
        assertEquals(6, space("Office").palette)
        assertFalse(pending())
    }

    @Test fun aSpaceDeletedOnTheAccountGoesToTheTrashAndComesBackWhenRestored() = runBlocking {
        twoPhones()
        sync.sync()
        later()
        server.spaces.remove(WORK)
        server.tombstones[WORK] = clock.instant()
        sync.sync()
        assertNull(here().firstOrNull { it.name == "Work" })
        val entry = trash.observeTrash().first().single()
        assertTrue(entry.label, entry.label.startsWith("Space “Work”"))
        assertFalse(pending())
        later()
        assertTrue(trash.restore(entry.id))
        assertTrue(pending())
        sync.sync()
        assertEquals("Work", server.spaces.getValue(WORK).name)
        assertFalse(WORK in server.tombstones)
        assertFalse(pending())
    }

    @Test fun aSpaceDeletedHereIsDeletedOnTheAccount() = runBlocking {
        twoPhones()
        sync.sync()
        later()
        assertNotNull(spaces.delete(space("Work").id, null))
        assertTrue(pending())
        sync.sync()
        assertFalse(WORK in server.spaces)
        assertTrue(WORK in server.tombstones)
        assertFalse(pending())
        // and again: nothing more to send
        val writes = server.writes
        sync.sync()
        assertEquals(writes, server.writes)
    }

    @Test fun aSpaceChangedHereAfterItWasDeletedThereGoesBack() = runBlocking {
        twoPhones()
        sync.sync()
        later()
        server.spaces.remove(WORK)
        server.tombstones[WORK] = clock.instant()
        later()
        spaces.update(space("Work").copy(prompt = "still here"))
        sync.sync()
        assertEquals("still here", server.spaces.getValue(WORK).prompt)
        assertEquals("still here", space("Work").prompt)
        assertTrue(trash.observeTrash().first().isEmpty())
    }

    @Test fun theLastSpaceStaysAndGoesBackToTheAccount() = runBlocking {
        sync.sync()
        val personal = server.named("Personal").key
        later()
        server.spaces.remove(personal)
        server.tombstones[personal] = clock.instant()
        later()
        sync.sync()
        assertEquals(listOf("Personal"), here().map { it.name })
        assertTrue(pending())
        sync.sync()
        assertEquals("Personal", server.spaces.getValue(personal).name)
        assertFalse(pending())
    }

    @Test fun anotherAccountGetsWhatIsHereAsNew() = runBlocking {
        twoPhones()
        sync.sync()
        spaces.delete(space("Uni").id, null)
        val other = SpaceServer(clock)
        assertEquals(SyncSpacesResult.Synced, syncFor(other, "grace@example.com").sync())
        assertEquals(setOf("Personal", "Work"), other.spaces.values.map { it.name }.toSet())
        assertTrue(other.tombstones.isEmpty())
        assertEquals(listOf("Personal", "Work"), here().map { it.name })
    }

    @Test fun anIdOfAnotherAccountIsReplaced() = runBlocking {
        val taken = "00000000-0000-4000-8000-000000000001"
        server.foreign += taken
        ids += taken
        sync.sync()
        assertTrue(server.spaces.isEmpty())
        assertTrue(pending())
        sync.sync()
        assertEquals(listOf("Personal"), server.spaces.values.map { it.name })
        assertFalse(taken in server.spaces)
        assertFalse(pending())
    }

    @Test fun aChangeMadeWhileTheAnswerTravelsIsSentNextTime() = runBlocking {
        twoPhones()
        sync.sync()
        later()
        spaces.update(space("Uni").copy(palette = 5))
        server.beforeAnswer = {
            later()
            runBlocking { spaces.update(space("Uni").copy(name = "Thesis")) }
        }
        sync.sync()
        assertEquals("Thesis", space("Thesis").name)
        assertEquals(5, server.named("Uni").value.palette)
        assertTrue(pending())
        sync.sync()
        assertEquals("Thesis", server.named("Thesis").value.name)
        assertFalse(pending())
    }

    @Test fun whatComesFromTheAccountIsNotSentBack() = runBlocking {
        twoPhones()
        sync.sync()
        later()
        server.spaces[WORK] = server.spaces.getValue(WORK).copy(name = "Office", updatedAt = clock.instant())
        sync.sync()
        assertFalse(pending())
        val writes = server.writes
        sync.sync()
        sync.sync()
        assertEquals(writes, server.writes)
    }

    @Test fun withoutTheServerNothingChangesAndItIsTriedAgain() = runBlocking {
        twoPhones()
        server.down = true
        assertEquals(SyncSpacesResult.Failed(CloudError.Unreachable), sync.sync())
        assertTrue(pending())
        assertEquals(listOf("Personal", "Uni"), here().map { it.name })
        server.down = false
        assertEquals(SyncSpacesResult.Synced, sync.sync())
        assertFalse(pending())
    }

    @Test fun signedOutThereIsNothingToDo() = runBlocking {
        val http = CloudHttp(server, Dispatchers.Unconfined)
        val signedOut = CloudSpaceSyncRepository(CloudSession(CloudApi(http), MemoryVault(), clock), SpacesApi(http), RoomSpaceSyncStore(data, clock))
        assertEquals(SyncSpacesResult.NotSignedIn, signedOut.sync())
        assertTrue(server.requests.isEmpty())
    }

    @Test fun orderAndPeopleStayHere() = runBlocking {
        twoPhones()
        sync.sync()
        spaces.move(0, 2)
        spaces.addPerson(space("Uni").id, "Luca")
        assertFalse(pending())
        assertEquals(listOf("Uni", "Work", "Personal"), here().map { it.name })
        // what the account changes keeps them
        later()
        val uni = server.named("Uni").key
        server.spaces[uni] = server.spaces.getValue(uni).copy(prompt = "exams", updatedAt = clock.instant())
        sync.sync()
        assertEquals(listOf("Uni", "Work", "Personal"), here().map { it.name })
        assertEquals(listOf("Luca"), space("Uni").people.map { it.name })
        assertEquals("exams", space("Uni").prompt)
    }

    @Test fun aDeletedAccountIsForgottenAndTheSpacesStay() = runBlocking {
        twoPhones()
        sync.sync()
        spaces.delete(space("Uni").id, null)
        sync.forgetAccount()
        assertEquals(listOf("Personal", "Work"), here().map { it.name })
        assertTrue(pending())
        // the same email made again is a new account: everything here is new to it
        val again = SpaceServer(clock)
        assertEquals(SyncSpacesResult.Synced, syncFor(again).sync())
        assertEquals(setOf("Personal", "Work"), again.spaces.values.map { it.name }.toSet())
        assertTrue(again.tombstones.isEmpty())
        assertFalse(PERSONAL in again.spaces)
    }

    @Test fun erasingThisPhoneLeavesTheAccountAndItsSpacesComeBack() = runBlocking {
        twoPhones()
        sync.sync()
        RoomTransferRepository(data).eraseAll()
        assertEquals(listOf("Personal"), here().map { it.name })
        sync.sync()
        assertTrue(server.tombstones.isEmpty())
        assertEquals(setOf("Personal", "Uni", "Work"), server.spaces.values.map { it.name }.toSet())
        assertEquals(listOf("Personal", "Uni", "Work"), here().map { it.name }.sorted())
        // Personal joined the account's: its colour is the account's
        assertEquals(1, server.spaces.getValue(PERSONAL).palette)
        assertEquals(1, space("Personal").palette)
        assertFalse(pending())
    }

    private companion object {
        const val ADDRESS = "http://10.0.2.2:8080"
        const val PERSONAL = "11111111-1111-4111-8111-111111111111"
        const val WORK = "22222222-2222-4222-8222-222222222222"
    }
}
