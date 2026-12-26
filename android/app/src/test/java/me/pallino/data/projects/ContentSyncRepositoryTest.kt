package me.pallino.data.projects

import androidx.test.core.app.ApplicationProvider
import me.pallino.data.account.CloudProfile
import me.pallino.data.account.MemoryVault
import me.pallino.data.account.MovingClock
import me.pallino.data.account.local.SavedSession
import me.pallino.data.account.remote.HttpCloudApi
import me.pallino.data.account.remote.VaultCloudSession
import me.pallino.data.local.PallinoDatabase
import me.pallino.data.local.RoomStore
import me.pallino.data.remote.CloudHttp
import me.pallino.data.remote.CloudJson
import me.pallino.data.remote.HttpRequest
import me.pallino.data.remote.HttpResponse
import me.pallino.data.remote.HttpTransport
import me.pallino.data.remote.EventStream
import me.pallino.data.spaces.SyncSpacesResult
import me.pallino.data.spaces.local.RoomSpaceSyncStore
import me.pallino.data.spaces.remote.SpaceDto
import me.pallino.data.spaces.remote.SseSpaceEvents
import me.pallino.data.spaces.remote.HttpSpacesApi
import me.pallino.data.spaces.remote.SyncResponseDto
import me.pallino.data.sync.local.RoomContentSyncStore
import me.pallino.data.sync.remote.CloudContentSyncRepository
import me.pallino.data.sync.remote.CloudCapabilitiesRepository
import me.pallino.data.sync.remote.HttpCapabilitiesApi
import me.pallino.data.SpaceId
import me.pallino.data.spaces.LocalSpace
import me.pallino.data.sync.SyncCheck
import me.pallino.data.sync.SyncRequest
import me.pallino.data.sync.remote.ContentSyncRequestDto
import me.pallino.data.sync.remote.HttpSyncApi
import me.pallino.data.sync.remote.RemoteProjectDto
import me.pallino.data.sync.remote.SyncDeltaDto
import me.pallino.data.sync.remote.SyncOutcomeDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

/** The real HTTP adapter, Room queue and merge run together; the server limits pages independently of pushes. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ContentSyncRepositoryTest {
    private val clock = MovingClock(Instant.parse("2026-11-03T10:00:00Z"))
    private val db = PallinoDatabase.inMemory(ApplicationProvider.getApplicationContext())
    private val data = RoomStore(db, clock, Dispatchers.Unconfined).also { it.prepare() }
    private val spaces = RoomSpaceSyncStore(data, clock)
    private val store = RoomContentSyncStore(data, spaces)
    private val requests = mutableListOf<ContentSyncRequestDto>()
    /** Every POST /v1/sync as it traveled. */
    private val bodies = mutableListOf<String>()
    private var down = false
    private var capabilities = "{}"
    /** The account's history, as pallino-cloud names it; another one is a server restored from a backup. */
    private var epoch = "e1"
    private var revision = 1L
    private val projects = linkedMapOf<String, RemoteProjectDto>()
    private val parent = SpaceDto("remote-space", "Personal", 1, updatedAt = clock.instant().toString())
    /** The account's spaces: [parent] from another phone, and those this phone sends, as the account would keep them. */
    private val accountSpaces = linkedMapOf(parent.id to parent)
    private val transport = HttpTransport { request -> answer(request) }
    private fun answer(request: HttpRequest): HttpResponse {
        if (down) throw java.io.IOException("no network")
        if (request.url.endsWith("/v1/capabilities")) return HttpResponse(200, capabilities)
        if (request.method == "GET") return HttpResponse(200, CloudJson.encodeToString(accountSpaces.values.toList()))
        bodies += request.body!!
        val input = CloudJson.decodeFromString<ContentSyncRequestDto>(request.body!!)
        requests += input
        if ((input.epoch != null && input.epoch != epoch) || input.since > revision || input.projects.any { it.baseRevision > revision }) {
            return HttpResponse(409, """{"error":{"code":"reset_required","message":"reset_required"},"epoch":"$epoch"}""")
        }
        // the latest change wins, as on the account; a change is a new revision
        input.spaces.forEach { s ->
            val kept = accountSpaces[s.id]
            if (kept == null || Instant.parse(s.updatedAt).isAfter(Instant.parse(kept.updatedAt))) {
                accountSpaces[s.id] = SpaceDto(s.id, s.name, s.palette, s.prompt, updatedAt = s.updatedAt)
                revision++
            }
        }
        val outcomes = input.projects.map { p ->
            // what the account refuses as it is: nothing saved, and the rest goes on
            if (p.name.length > 100) return@map SyncOutcomeDto(p.id, "invalid", reason = "name")
            val existing = projects[p.id]
            val icon = p.icon ?: existing?.icon
            val current = if (existing?.name == p.name && existing.icon == icon) existing
                else RemoteProjectDto(p.id, p.spaceId, p.name, p.updatedAt, ++revision, icon).also { projects[it.id] = it }
            SyncOutcomeDto(p.id, "settled", current)
        }
        val page = projects.values.filter { it.revision > input.since }.sortedBy { it.revision }.take(101)
        val more = page.size > 100
        val delta = SyncDeltaDto(revision, if (more) page[99].revision else revision, more, page.take(100), emptyList(), outcomes, SyncResponseDto(accountSpaces.values.toList()), epoch = epoch)
        return HttpResponse(200, CloudJson.encodeToString(delta))
    }
    private val far = Instant.parse("2027-01-01T00:00:00Z")
    private val signedIn = SavedSession("https://example.test", CloudProfile("a@example.test", "A", "B", "id"), "token", far, "refresh", far)
    private fun repository(saved: SavedSession? = signedIn): CloudContentSyncRepository {
        val http = CloudHttp(transport, Dispatchers.Unconfined)
        val session = VaultCloudSession(HttpCloudApi(http), MemoryVault(saved), clock)
        return CloudContentSyncRepository(session, HttpSyncApi(http), HttpSpacesApi(http), spaces, store,
            SseSpaceEvents(session, EventStream { error("not used") }, Dispatchers.Unconfined),
            CloudCapabilitiesRepository(session, HttpCapabilitiesApi(http)))
    }
    @After fun close() = db.close()

    @Test fun onlyServersThatAnnounceIconsGetTheFieldEvenOnProtocolTwo() = runBlocking {
        val id = data.edit { addProject(spaces.first().id, "Garden").id }
        assertEquals(SyncSpacesResult.Synced, repository().sync())
        capabilities = """{"sync":{"protocol":2,"kinds":["project"]}}"""
        val old = repository()
        data.edit { renameProject(id, "Plants") }
        assertEquals(SyncSpacesResult.Synced, old.sync())
        assertTrue(bodies.none { "\"icon\"" in it })
        data.edit { setProjectIcon(id, "home") }
        assertFalse(old.observePending().first())

        capabilities = """{"sync":{"protocol":2,"kinds":["project"],"project_icons":true}}"""
        val sync = repository()
        assertEquals(SyncSpacesResult.Synced, sync.sync())
        val base = projects.values.single().revision
        data.edit { setProjectIcon(id, "travel") }
        assertTrue(sync.observePending().first())
        assertEquals(SyncSpacesResult.Synced, sync.sync())
        assertEquals("travel", projects.values.single().icon)
        assertEquals(base, requests.last().projects.single().baseRevision)
        assertFalse(sync.observePending().first())
        data.edit { setProjectIcon(id, "") }
        assertEquals(SyncSpacesResult.Synced, sync.sync())
        assertTrue("\"icon\":\"\"" in bodies.last())
        assertEquals("", projects.values.single().icon)
        assertFalse(sync.observePending().first())
    }

    @Test fun aPhoneStartingOfflineRemembersToQueueAnIconChange() = runBlocking {
        capabilities = """{"sync":{"protocol":2,"project_icons":true}}"""
        val id = data.edit { addProject(spaces.first().id, "Garden").id }
        assertEquals(SyncSpacesResult.Synced, repository().sync())
        val restarted = repository()
        down = true
        assertTrue(restarted.sync() is SyncSpacesResult.Failed)
        data.edit { setProjectIcon(id, "gift") }
        assertTrue(restarted.observePending().first())
        down = false
        assertEquals(SyncSpacesResult.Synced, restarted.sync())
        assertEquals("gift", projects.values.single().icon)
        assertFalse(restarted.observePending().first())
    }

    @Test fun aFutureIconSurvivesARenameAndABadBackupKeyDoesNotBlockTheProject() = runBlocking {
        capabilities = """{"sync":{"protocol":2,"project_icons":true}}"""
        val sync = repository()
        val project = RemoteProjectDto("p", parent.id, "Garden", parent.updatedAt, ++revision, "future-key_2")
        projects[project.id] = project
        assertEquals(SyncSpacesResult.Synced, sync.sync())
        val id = data.edit { projects.single().id }
        assertEquals("future-key_2", data.edit { project(id)!!.icon })
        data.edit {
            renameProject(id, "New name")
            setProjectIcon(addProject(spaces.first().id, "From backup").id, "Bad key")
        }
        assertEquals(SyncSpacesResult.Synced, sync.sync())
        val sent = requests.last().projects.associateBy { it.name }
        assertEquals("future-key_2", sent.getValue("New name").icon)
        assertNull(sent.getValue("From backup").icon)
        assertFalse(sync.observePending().first())
    }

    @Test fun moreThanTwoHundredLocalWritesDrainEvenAfterThePullHasNoMorePages() = runBlocking {
        data.edit { val space = spaces.first().id; repeat(205) { addProject(space, "Project $it") } }
        assertEquals(SyncSpacesResult.Synced, repository().sync())
        assertEquals(205, projects.size)
        assertTrue(requests.all { it.projects.size + it.deleted.size <= 200 })
        assertTrue(store.prepare().isEmpty())
        assertEquals(revision, store.cursor())
    }
    @Test fun firstConnectionFinishesAllPagesBeforeUploadingLocalProjects() = runBlocking {
        repeat(205) { i -> projects["remote-$i"] = RemoteProjectDto("remote-$i", parent.id, "Remote $i", parent.updatedAt, ++revision) }
        data.edit { addProject(spaces.first().id, "Local") }
        assertEquals(SyncSpacesResult.Synced, repository().sync())
        assertTrue(requests.take(3).all { it.projects.isEmpty() })
        assertTrue(requests.drop(3).any { it.projects.isNotEmpty() })
        assertEquals(206, data.edit { projects.size })
        assertEquals(revision, store.cursor())
    }

    @Test fun aCheckWithNothingNewAsksOnlyForTheAccountsRevision() = runBlocking {
        data.edit { addProject(spaces.first().id, "Thesis") }
        val sync = repository()
        assertEquals(SyncSpacesResult.Synced, sync.sync())
        bodies.clear()
        assertEquals(SyncCheck.UpToDate, sync.check())
        // one request with where this phone has reached, and nothing of its spaces or projects
        assertEquals(listOf("""{"since":$revision,"epoch":"e1"}"""), bodies)
        assertEquals(revision, store.cursor())
    }
    @Test fun aCheckFindsWhatAnotherPhoneChangedAndTheSyncBringsIt() = runBlocking {
        val sync = repository()
        assertEquals(SyncSpacesResult.Synced, sync.sync())
        projects["elsewhere"] = RemoteProjectDto("elsewhere", parent.id, "From another phone", parent.updatedAt, ++revision)
        assertEquals(SyncCheck.Due, sync.check())
        assertEquals(SyncSpacesResult.Synced, sync.sync())
        assertTrue(data.edit { projects.any { it.name == "From another phone" } })
        assertEquals(SyncCheck.UpToDate, sync.check())
    }
    @Test fun somethingToSendIsDueWithoutAsking() = runBlocking {
        val sync = repository()
        assertEquals(SyncSpacesResult.Synced, sync.sync())
        data.edit { addProject(spaces.first().id, "Written offline") }
        bodies.clear()
        down = true
        assertEquals(SyncCheck.Due, sync.check())
        assertTrue(bodies.isEmpty())
    }
    @Test fun aPhoneNeverInStepWithTheAccountIsDueWithoutAsking() = runBlocking {
        assertEquals(SyncCheck.Due, repository().check())
        assertTrue(bodies.isEmpty())
    }
    @Test fun aCheckWithNoNetworkFailsAndSignedOutThereIsNothingToCheck() = runBlocking {
        val sync = repository()
        assertEquals(SyncSpacesResult.Synced, sync.sync())
        down = true
        assertEquals(SyncCheck.Failed(me.pallino.data.account.CloudError.Unreachable), sync.check())
        assertEquals(SyncCheck.NotSignedIn, repository(saved = null).check())
    }
    @Test fun aSpaceWithoutAnIdOnTheAccountIsNotSentAsItIs() {
        // one made while a sync runs: it gets its id, and goes, at the next
        val known = LocalSpace(SpaceId("1"), "Personal", 1, "", "remote-space", clock.instant())
        val fresh = LocalSpace(SpaceId("2"), "Uni", 3, "", null, clock.instant())
        assertEquals(listOf("remote-space"), ContentSyncRequestDto.of(SyncRequest(4, spaces = listOf(known, fresh))).spaces.map { it.id })
    }

    @Test fun theHistoryOfTheCursorGoesWithIt() = runBlocking {
        val sync = repository()
        assertEquals(SyncSpacesResult.Synced, sync.sync())
        assertEquals("e1", store.epoch())
        assertEquals(null, requests.first().epoch)
        assertEquals(SyncCheck.UpToDate, sync.check())
        assertTrue(bodies.last().contains("\"epoch\":\"e1\""))
    }
    @Test fun aServerRestoredFromABackupGetsEverythingAgainAndNothingHereIsTouched() = runBlocking {
        data.edit { addProject(spaces.first().id, "Thesis") }
        val sync = repository()
        assertEquals(SyncSpacesResult.Synced, sync.sync())
        // the backup was from before: no project, an older head, another history
        projects.clear()
        revision = 1
        epoch = "e2"
        assertEquals(SyncCheck.Due, sync.check())
        assertEquals(SyncSpacesResult.Synced, sync.sync())
        assertEquals(listOf("Thesis"), projects.values.map { it.name })
        assertEquals(listOf("Thesis"), data.edit { this.projects.map { it.name } })
        assertEquals("e2", store.epoch())
        assertEquals(SyncCheck.UpToDate, sync.check())
    }
    @Test fun aResetDuringASyncStartsItAgainOnce() = runBlocking {
        val sync = repository()
        assertEquals(SyncSpacesResult.Synced, sync.sync())
        data.edit { addProject(spaces.first().id, "Written meanwhile") }
        epoch = "e2"
        assertEquals(SyncSpacesResult.Synced, sync.sync())
        assertEquals(listOf("Written meanwhile"), projects.values.map { it.name })
        assertEquals("e2", store.epoch())
        assertEquals(SyncCheck.UpToDate, sync.check())
    }
    @Test fun aProjectTheAccountRefusesIsShownAndWaitsUntilItChanges() = runBlocking {
        val long = "x".repeat(101)
        data.edit { val space = spaces.first().id; addProject(space, long); addProject(space, "Fine") }
        val sync = repository()
        assertEquals(SyncSpacesResult.Synced, sync.sync())
        assertEquals(listOf("Fine"), projects.values.map { it.name })
        assertEquals(listOf(me.pallino.data.sync.RefusedProject(long, "name")), sync.observeRefused().first())
        assertEquals(SyncCheck.UpToDate, sync.check())
        requests.clear()
        assertEquals(SyncSpacesResult.Synced, sync.sync())
        assertTrue(requests.all { it.projects.isEmpty() })
        data.edit { val p = this.projects.first { it.name == long }; renameProject(p.id, "Short") }
        assertEquals(SyncSpacesResult.Synced, sync.sync())
        assertEquals(setOf("Fine", "Short"), projects.values.map { it.name }.toSet())
        assertTrue(sync.observeRefused().first().isEmpty())
    }

    @Test fun aSyncWithNothingNewIsOneRequestOfWhereThisPhoneIs() = runBlocking {
        data.edit { addProject(spaces.first().id, "Thesis") }
        val sync = repository()
        assertEquals(SyncSpacesResult.Synced, sync.sync())
        bodies.clear()
        assertEquals(SyncSpacesResult.Synced, sync.sync())
        assertEquals(listOf("""{"since":$revision,"epoch":"e1"}"""), bodies)
    }
    @Test fun withProtocolOneWhatIsNewComesInAWholeSyncAfterTheQuestion() = runBlocking {
        val sync = repository()
        assertEquals(SyncSpacesResult.Synced, sync.sync())
        projects["elsewhere"] = RemoteProjectDto("elsewhere", parent.id, "From another phone", parent.updatedAt, ++revision)
        bodies.clear()
        assertEquals(SyncSpacesResult.Synced, sync.sync())
        assertEquals(2, bodies.size)
        assertTrue(data.edit { projects.any { it.name == "From another phone" } })
    }
}
