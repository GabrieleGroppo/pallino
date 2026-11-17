package com.gabriele.pallino.data.spaces

import androidx.test.core.app.ApplicationProvider
import com.gabriele.pallino.data.Backup
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.TaskId
import com.gabriele.pallino.data.account.CloudError
import com.gabriele.pallino.data.account.CloudProfile
import com.gabriele.pallino.data.account.MemoryVault
import com.gabriele.pallino.data.account.MovingClock
import com.gabriele.pallino.data.account.local.SavedSession
import com.gabriele.pallino.data.account.remote.HttpCloudApi
import com.gabriele.pallino.data.account.remote.VaultCloudSession
import com.gabriele.pallino.data.local.PallinoDatabase
import com.gabriele.pallino.data.local.RoomStore
import com.gabriele.pallino.data.remote.CloudHttp
import com.gabriele.pallino.data.spaces.local.RoomSpaceConflictRepository
import com.gabriele.pallino.data.spaces.local.RoomSpaceRepository
import com.gabriele.pallino.data.spaces.local.RoomSpaceSyncStore
import com.gabriele.pallino.data.spaces.remote.CloudSpaceSyncRepository
import com.gabriele.pallino.data.spaces.remote.HttpSpacesApi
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
    private val conflicts = RoomSpaceConflictRepository(data)
    private val server = SpaceServer(clock)
    private val far = Instant.parse("2027-01-01T00:00:00Z")
    private val ids = ArrayDeque<String>()

    private fun syncFor(server: SpaceServer, email: String = "ada@example.com", store: RoomStore = data): CloudSpaceSyncRepository {
        val http = CloudHttp(server, Dispatchers.Unconfined)
        val vault = MemoryVault(SavedSession(ADDRESS, CloudProfile(email, "Ada", "Lovelace"), "a", far, "r", far))
        val session = VaultCloudSession(HttpCloudApi(http), vault, clock)
        return CloudSpaceSyncRepository(session, HttpSpacesApi(http), RoomSpaceSyncStore(store, clock)) {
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

    @Test fun theFirstSyncTakesWhatIsHereToTheAccountAndAnEmptySpaceJoinsTheSameName() = runBlocking {
        twoPhones()
        assertTrue(pending())
        assertEquals(SyncSpacesResult.Synced, sync.sync())
        assertEquals(listOf("Personal", "Uni", "Work"), here().map { it.name })
        assertEquals(setOf("Personal", "Uni", "Work"), server.spaces.values.map { it.name }.toSet())
        // one Personal, the account's: nothing was in the one here, so nothing of it counts, not even its colour
        assertEquals(1, server.spaces.values.count { it.name == "Personal" })
        assertEquals(4, server.spaces.getValue(PERSONAL).palette)
        assertEquals(4, space("Personal").palette)
        assertEquals("office", space("Work").prompt)
        assertTrue(conflicts.observeConflicts().first().isEmpty())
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
        // the space's own id, the first choice: the account says it's someone else's
        val taken = space("Personal").id.value
        server.foreign += taken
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
        val signedOut = CloudSpaceSyncRepository(VaultCloudSession(HttpCloudApi(http), MemoryVault(), clock), HttpSpacesApi(http), RoomSpaceSyncStore(data, clock))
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
        assertEquals(4, server.spaces.getValue(PERSONAL).palette)
        assertEquals(4, space("Personal").palette)
        assertFalse(pending())
    }

    /** "Uni" on the account with the id [onAccount], and another here with something in it. */
    private suspend fun twoUnis(onAccount: String = LOWEST): SpaceId {
        server.spaces[onAccount] = SpaceServer.Stored("Uni", 2, "exams", Instant.parse("2026-11-01T09:00:00Z"))
        val local = (spaces.add("Uni", 3) as AddSpaceResult.Added).id
        data.edit { addTask(Task(TaskId.new(), local, "Read")) }
        return local
    }

    /** Both stay, nothing mixes, and the number reaches the account; then nothing moves any more. */
    private suspend fun theyStayTwo(local: SpaceId, numbered: SpaceId) {
        assertEquals(SyncSpacesResult.Synced, sync.sync())
        assertEquals(setOf("Personal", "Uni", "Uni 2"), here().map { it.name }.toSet())
        assertEquals("Uni 2", here().single { it.id == numbered }.name)
        assertEquals(1, data.edit { tasks.count { it.space == local } })
        assertTrue(pending())
        later()
        sync.sync()
        assertEquals(setOf("Personal", "Uni", "Uni 2"), server.spaces.values.map { it.name }.toSet())
        assertFalse(pending())
        val writes = server.writes
        later()
        sync.sync()
        sync.sync()
        assertEquals(writes, server.writes)
        assertEquals(setOf("Personal", "Uni", "Uni 2"), here().map { it.name }.toSet())
    }

    @Test fun twoSpacesWithOneNameStayTwoWhenTheOneHereTakesTheNumber() = runBlocking {
        val local = twoUnis(LOWEST)
        theyStayTwo(local, numbered = local)
        assertEquals("Uni", server.spaces.getValue(LOWEST).name)
        assertEquals("Uni 2", server.spaces.getValue(local.value).name)
    }

    @Test fun twoSpacesWithOneNameStayTwoWhenTheAccountsTakesTheNumber() = runBlocking {
        val local = twoUnis(HIGHEST)
        theyStayTwo(local, numbered = SpaceId(HIGHEST))
        assertEquals("Uni 2", server.spaces.getValue(HIGHEST).name)
        assertEquals("exams", server.spaces.getValue(HIGHEST).prompt)
        assertEquals("Uni", server.spaces.getValue(local.value).name)
    }

    @Test fun theUserIsAskedAndCanKeepBoth() = runBlocking {
        val local = twoUnis()
        sync.sync()
        val conflict = conflicts.observeConflicts().first().single()
        assertEquals(SpaceNameConflict(SpaceId(LOWEST), "Uni", local, "Uni 2"), conflict)
        conflicts.keepBoth(conflict)
        assertTrue(conflicts.observeConflicts().first().isEmpty())
        assertEquals(setOf("Personal", "Uni", "Uni 2"), here().map { it.name }.toSet())
        // not asked again
        later()
        sync.sync()
        sync.sync()
        assertTrue(conflicts.observeConflicts().first().isEmpty())
    }

    @Test fun mergingMovesWhatIsInItAndTheAccountHasOneLeft() = runBlocking {
        val local = twoUnis()
        sync.sync()
        later()
        sync.sync()
        assertTrue(conflicts.merge(conflicts.observeConflicts().first().single()))
        assertTrue(conflicts.observeConflicts().first().isEmpty())
        assertEquals(1, here().count { it.name == "Uni" })
        assertNull(here().firstOrNull { it.id == local })
        assertEquals(setOf(SpaceId(LOWEST)), data.edit { tasks.map { it.space }.toSet() })
        assertTrue(trash.observeTrash().first().single().label.startsWith("Space “Uni 2”"))
        assertTrue(pending())
        later()
        sync.sync()
        assertEquals(setOf("Personal", "Uni"), server.spaces.values.map { it.name }.toSet())
        assertEquals(setOf(local.value), server.tombstones.keys)
        assertFalse(pending())
    }

    @Test fun aSpaceTheUserRenamedHasDecided() = runBlocking {
        twoUnis()
        sync.sync()
        val conflict = conflicts.observeConflicts().first().single()
        spaces.update(here().single { it.id == conflict.renamed }.copy(name = "Thesis"))
        assertTrue(conflicts.observeConflicts().first().isEmpty())
    }

    @Test fun twoPhonesLookingAtTheSameAnswerRenameTheSameSpace() = runBlocking {
        server.spaces[UNI] = SpaceServer.Stored("Uni", 1, "", Instant.parse("2026-11-01T09:00:00Z"))
        server.spaces[WORK] = SpaceServer.Stored("Uni", 2, "", Instant.parse("2026-11-01T09:00:00Z"))
        val otherDb = PallinoDatabase.inMemory(ApplicationProvider.getApplicationContext())
        try {
            val otherData = RoomStore(otherDb, clock, Dispatchers.Unconfined).also { it.prepare() }
            val other = syncFor(server, store = otherData)
            // both get the answer before either has sent anything
            sync.sync()
            other.sync()
            later()
            sync.sync()
            other.sync()
            later()
            val writes = server.writes
            repeat(3) { sync.sync(); other.sync() }
            assertEquals(writes, server.writes)
            // the lower id keeps the name, on the account and on both phones
            assertEquals("Uni", server.spaces.getValue(WORK).name)
            assertEquals("Uni 2", server.spaces.getValue(UNI).name)
            val names = setOf("Personal", "Uni", "Uni 2")
            assertEquals(names, here().map { it.name }.toSet())
            assertEquals(names, RoomSpaceRepository(otherData).observeSpaces().first().map { it.name }.toSet())
        } finally {
            otherDb.close()
        }
    }

    @Test fun aClockBehindStillGetsTheNumberToTheAccount() = runBlocking {
        // the account's spaces changed "later" than this phone's clock says it is now
        val ahead = clock.instant().plus(Duration.ofDays(1))
        server.spaces[UNI] = SpaceServer.Stored("Uni", 1, "", ahead)
        server.spaces[WORK] = SpaceServer.Stored("Uni", 2, "", ahead)
        sync.sync()
        clock.advance(Duration.ofDays(2))
        sync.sync()
        assertEquals(setOf("Uni", "Uni 2"), listOf(UNI, WORK).map { server.spaces.getValue(it).name }.toSet())
    }

    @Test fun twoSpacesSwappingNamesTakeNoNumber() = runBlocking {
        twoPhones()
        sync.sync()
        later()
        val at = clock.instant()
        server.spaces[PERSONAL] = server.spaces.getValue(PERSONAL).copy(name = "Work", updatedAt = at)
        server.spaces[WORK] = server.spaces.getValue(WORK).copy(name = "Personal", updatedAt = at)
        val writes = server.writes
        sync.sync()
        assertEquals(setOf("Personal", "Uni", "Work"), here().map { it.name }.toSet())
        assertFalse(pending())
        assertEquals(writes, server.writes)
        assertTrue(conflicts.observeConflicts().first().isEmpty())
    }

    @Test fun aNameLeftInTheSameAnswerIsFreeForANewSpace() = runBlocking {
        twoPhones()
        sync.sync()
        later()
        server.spaces[WORK] = server.spaces.getValue(WORK).copy(name = "Office", updatedAt = clock.instant())
        server.spaces[UNI] = SpaceServer.Stored("Work", 5, "", clock.instant())
        sync.sync()
        assertEquals(setOf("Personal", "Uni", "Office", "Work"), here().map { it.name }.toSet())
        assertFalse(pending())
    }

    @Test fun aNameLeftByASpaceDeletedThereIsFree() = runBlocking {
        twoPhones()
        sync.sync()
        later()
        server.spaces.remove(WORK)
        server.tombstones[WORK] = clock.instant()
        server.spaces[UNI] = SpaceServer.Stored("Work", 5, "", clock.instant())
        sync.sync()
        assertEquals(setOf("Personal", "Uni", "Work"), here().map { it.name }.toSet())
        assertEquals(UNI, here().single { it.name == "Work" }.id.value)
        assertFalse(pending())
    }

    @Test fun aBackupRestoredJoinsTheSameIdsWithoutAsking() = runBlocking {
        val local = twoUnis()
        // only the one from here on the account
        server.spaces.remove(LOWEST)
        sync.sync()
        val uniOnAccount = server.named("Uni").key
        assertEquals(local.value, uniOnAccount)
        val transfer = RoomTransferRepository(data)
        val backup = Backup.read(transfer.exportBackup())
        transfer.restoreBackup(backup)
        later()
        // changed on another phone meanwhile: the account's fields win, and there is still one space
        server.spaces[uniOnAccount] = server.spaces.getValue(uniOnAccount).copy(prompt = "exams", updatedAt = clock.instant())
        sync.sync()
        assertEquals(1, server.spaces.values.count { it.name == "Uni" })
        assertEquals(1, here().count { it.name == "Uni" })
        assertEquals("exams", space("Uni").prompt)
        assertEquals(1, data.edit { tasks.count { it.space == local } })
        assertTrue(conflicts.observeConflicts().first().isEmpty())
        assertFalse(pending())
    }

    private companion object {
        const val ADDRESS = "http://10.0.2.2:8080"
        const val PERSONAL = "11111111-1111-4111-8111-111111111111"
        const val WORK = "22222222-2222-4222-8222-222222222222"
        const val UNI = "33333333-3333-4333-8333-333333333333"
        const val LOWEST = "00000000-0000-4000-8000-000000000000"
        const val HIGHEST = "ffffffff-ffff-4fff-8fff-ffffffffffff"
    }
}
