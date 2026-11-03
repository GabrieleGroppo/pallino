package com.gabriele.pallino.data.projects

import androidx.test.core.app.ApplicationProvider
import com.gabriele.pallino.data.account.CloudProfile
import com.gabriele.pallino.data.account.MemoryVault
import com.gabriele.pallino.data.account.MovingClock
import com.gabriele.pallino.data.account.local.SavedSession
import com.gabriele.pallino.data.account.remote.CloudApi
import com.gabriele.pallino.data.account.remote.CloudSession
import com.gabriele.pallino.data.local.PallinoDatabase
import com.gabriele.pallino.data.local.RoomStore
import com.gabriele.pallino.data.remote.CloudHttp
import com.gabriele.pallino.data.remote.CloudJson
import com.gabriele.pallino.data.remote.HttpRequest
import com.gabriele.pallino.data.remote.HttpResponse
import com.gabriele.pallino.data.remote.HttpTransport
import com.gabriele.pallino.data.remote.EventStream
import com.gabriele.pallino.data.spaces.SyncSpacesResult
import com.gabriele.pallino.data.spaces.local.RoomSpaceSyncStore
import com.gabriele.pallino.data.spaces.remote.SpaceDto
import com.gabriele.pallino.data.spaces.remote.SpaceEvents
import com.gabriele.pallino.data.spaces.remote.SpacesApi
import com.gabriele.pallino.data.spaces.remote.SyncResponseDto
import com.gabriele.pallino.data.sync.local.RoomContentSyncStore
import com.gabriele.pallino.data.sync.remote.CloudContentSyncRepository
import com.gabriele.pallino.data.sync.remote.RemoteProject
import com.gabriele.pallino.data.sync.remote.SyncApi
import com.gabriele.pallino.data.sync.remote.SyncDelta
import com.gabriele.pallino.data.sync.remote.SyncOutcome
import com.gabriele.pallino.data.sync.remote.SyncRequest
import kotlinx.coroutines.Dispatchers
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
    private val requests = mutableListOf<SyncRequest>()
    private var revision = 1L
    private val projects = linkedMapOf<String, RemoteProject>()
    private val parent = SpaceDto("remote-space", "Personal", 1, updatedAt = clock.instant().toString())
    private val transport = HttpTransport { request -> answer(request) }
    private fun answer(request: HttpRequest): HttpResponse {
        if (request.method == "GET") return HttpResponse(200, CloudJson.encodeToString(listOf(parent)))
        val input = CloudJson.decodeFromString<SyncRequest>(request.body!!)
        requests += input
        val outcomes = input.projects.map { p ->
            val existing = projects[p.id]
            val current = if (existing?.name == p.name) existing else RemoteProject(p.id, p.spaceId, p.name, p.updatedAt, ++revision).also { projects[it.id] = it }
            SyncOutcome(p.id, "settled", current)
        }
        val page = projects.values.filter { it.revision > input.since }.sortedBy { it.revision }.take(101)
        val more = page.size > 100
        val delta = SyncDelta(revision, if (more) page[99].revision else revision, more, page.take(100), emptyList(), outcomes, SyncResponseDto(listOf(parent)))
        return HttpResponse(200, CloudJson.encodeToString(delta))
    }
    private fun repository(): CloudContentSyncRepository {
        val http = CloudHttp(transport, Dispatchers.Unconfined)
        val far = Instant.parse("2027-01-01T00:00:00Z")
        val session = CloudSession(CloudApi(http), MemoryVault(SavedSession("https://example.test", CloudProfile("a@example.test", "A", "B", "id"), "token", far, "refresh", far)), clock)
        return CloudContentSyncRepository(session, SyncApi(http), SpacesApi(http), spaces, store,
            SpaceEvents(session, EventStream { error("not used") }, Dispatchers.Unconfined))
    }
    @After fun close() = db.close()

    @Test fun moreThanTwoHundredLocalWritesDrainEvenAfterThePullHasNoMorePages() = runBlocking {
        data.edit { val space = spaces.first().id; repeat(205) { addProject(space, "Project $it") } }
        assertEquals(SyncSpacesResult.Synced, repository().sync())
        assertEquals(205, projects.size)
        assertTrue(requests.all { it.projects.size + it.deleted.size <= 200 })
        assertTrue(store.prepare().isEmpty())
        assertEquals(revision, store.cursor())
    }
    @Test fun firstConnectionFinishesAllPagesBeforeUploadingLocalProjects() = runBlocking {
        repeat(205) { i -> projects["remote-$i"] = RemoteProject("remote-$i", parent.id, "Remote $i", parent.updatedAt, ++revision) }
        data.edit { addProject(spaces.first().id, "Local") }
        assertEquals(SyncSpacesResult.Synced, repository().sync())
        assertTrue(requests.take(3).all { it.projects.isEmpty() })
        assertTrue(requests.drop(3).any { it.projects.isNotEmpty() })
        assertEquals(206, data.edit { projects.size })
        assertEquals(revision, store.cursor())
    }
}
