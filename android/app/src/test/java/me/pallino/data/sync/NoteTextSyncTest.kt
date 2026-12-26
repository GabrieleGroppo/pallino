package me.pallino.data.sync

import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import me.pallino.data.Note
import me.pallino.data.NoteId
import me.pallino.data.account.CloudProfile
import me.pallino.data.account.MemoryVault
import me.pallino.data.account.MovingClock
import me.pallino.data.account.local.SavedSession
import me.pallino.data.account.remote.HttpCloudApi
import me.pallino.data.account.remote.VaultCloudSession
import me.pallino.data.local.PallinoDatabase
import me.pallino.data.local.RoomStore
import me.pallino.data.remote.CloudHttp
import me.pallino.data.remote.EventStream
import me.pallino.data.remote.HttpTransport
import me.pallino.data.spaces.SyncSpacesResult
import me.pallino.data.spaces.local.RoomSpaceSyncStore
import me.pallino.data.spaces.remote.HttpSpacesApi
import me.pallino.data.spaces.remote.SseSpaceEvents
import me.pallino.data.sync.local.RoomContentSyncStore
import me.pallino.data.sync.remote.CloudCapabilitiesRepository
import me.pallino.data.sync.remote.CloudContentSyncRepository
import me.pallino.data.sync.remote.HttpCapabilitiesApi
import me.pallino.data.sync.remote.HttpSyncApi
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Duration
import java.time.Instant

/** The text of a note changed on two phones of one account, against [ContentServer]: nothing written is lost. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NoteTextSyncTest {
    private val clock = MovingClock(Instant.parse("2026-11-17T10:00:00Z"))
    private val server = ContentServer(clock)
    private val opened = mutableListOf<PallinoDatabase>()
    private val far = Instant.parse("2027-01-01T00:00:00Z")
    private val signedIn = SavedSession("https://example.test", CloudProfile("a@example.test", "Ada", "Test", "id"), "token", far, "refresh", far)

    private inner class Phone {
        /** Runs once, when the next request with a text has been answered and its answer is still travelling. */
        var meanwhile: (() -> Unit)? = null
        val db = PallinoDatabase.inMemory(ApplicationProvider.getApplicationContext()).also { opened += it }
        val data = RoomStore(db, clock, Dispatchers.Unconfined).also { it.prepare() }
        private val spaces = RoomSpaceSyncStore(data, clock)
        private val http = CloudHttp(HttpTransport { r -> server.send(r).also { if ("\"text\"" in r.body.orEmpty()) meanwhile?.let { meanwhile = null; it() } } }, Dispatchers.Unconfined)
        private val session = VaultCloudSession(HttpCloudApi(http), MemoryVault(signedIn), clock)
        val sync = CloudContentSyncRepository(session, HttpSyncApi(http), HttpSpacesApi(http), spaces, RoomContentSyncStore(data, spaces),
            SseSpaceEvents(session, EventStream { error("not used") }, Dispatchers.Unconfined), CloudCapabilitiesRepository(session, HttpCapabilitiesApi(http)), clock)
        suspend fun synced() = assertEquals(SyncSpacesResult.Synced, sync.sync())
        suspend fun body() = data.edit { notes.single().body }
        fun row() = db.data().noteSync(listOf(id.value)).single()
        /** Written a second after what was written last, on either phone. */
        suspend fun write(change: (String) -> String) {
            clock.advance(Duration.ofSeconds(1))
            data.edit { note(id)!!.let { updateNote(it.copy(body = change(it.body))) } }
        }
    }

    private var id = NoteId("")
    private lateinit var a: Phone
    private lateinit var b: Phone

    /** Two phones with the same note, as the account has it. */
    private suspend fun both(body: String = "First\n\nSecond") {
        a = Phone()
        id = a.data.edit { addNote(Note(NoteId.new(), spaces.first().id, "", body)).id }
        rest()
        a.synced()
        b = Phone()
        b.synced()
        assertEquals(body, b.body())
    }

    private fun rest() = clock.advance(Duration.ofMinutes(1))
    private suspend fun everywhere(body: String) {
        rest()
        repeat(2) { a.synced(); b.synced() }
        assertEquals(listOf(body, body, body), listOf(a.body(), b.body(), server.noteBody(id.value)))
        for (p in listOf(a, b)) {
            assertEquals(SyncCheck.UpToDate, p.sync.check())
            assertNull(p.row().textBase)
        }
    }

    @After fun close() = opened.forEach { it.close() }

    @Test fun aTextThatComesWhileOneIsBeingWrittenIsJoinedToItAtOnce() = runBlocking {
        both()
        b.write { it.replace("First", "First, from the other phone") }
        rest()
        b.synced()
        a.write { "$it, from here" }
        // what is written here still rests, and nothing of it goes
        a.synced()
        assertEquals("First, from the other phone\n\nSecond, from here", a.body())
        assertEquals("First, from the other phone\n\nSecond", server.noteBody(id.value))
        a.write { "$it again" }
        everywhere("First, from the other phone\n\nSecond, from here again")
    }

    @Test fun changedOnBothBeforeEitherWentTheNoteHasBothWhicheverGoesFirst() = runBlocking {
        both()
        a.write { it.replace("First", "First of a") }
        b.write { "$it of b" }
        everywhere("First of a\n\nSecond of b")
        b.write { it.replace("Second", "The second") }
        a.write { it.replace("First", "The first") }
        everywhere("The first of a\n\nThe second of b")
    }

    @Test fun aKeyTypedWhileTheAnswerTravelsGoesOnFromWhatWasSent() = runBlocking {
        both()
        a.write { "$it, one" }
        rest()
        a.meanwhile = { runBlocking { a.write { "$it two" } } }
        a.synced()
        assertEquals("First\n\nSecond, one", server.noteBody(id.value))
        a.row().let {
            assertTrue(it.textPending)
            assertEquals("\nFirst\n\nSecond, one", it.textBase)
        }
        b.synced()
        b.write { it.replace("one", "1").replace("First", "1st") }
        rest()
        b.synced()
        a.write { "$it three" }
        everywhere("1st\n\nSecond, 1 two three")
        assertEquals(emptyMap<String, List<String>>(), server.versions)
    }

    @Test fun ofTwoTextsFromOneNotKnownTheLaterStaysAndTheOtherIsInTheHistory() = runBlocking {
        both()
        a.write { "written before" }
        b.write { "written after" }
        // as rows from before version 18 are
        for (p in listOf(a, b)) p.db.data().upsertNoteSync(listOf(p.row().copy(textBase = null)))
        rest()
        a.synced()
        everywhere("written after")
        assertEquals(listOf("written before"), server.versions[id.value])
        // the one that comes is the later, while an older one still rests here
        a.write { "being written" }
        a.db.data().upsertNoteSync(listOf(a.row().copy(textBase = null)))
        b.write { "gone at once" }
        b.db.data().upsertNoteSync(listOf(b.row().copy(textUpdatedAt = clock.instant().toString(), textBase = null)))
        clock.advance(Duration.ofSeconds(14))
        a.synced()
        clock.advance(Duration.ofSeconds(1))
        b.synced()
        a.synced()
        everywhere("gone at once")
        assertEquals(listOf("written before", "being written"), server.versions[id.value])
    }

    @Test fun aPinPutElsewhereStaysAsTheTextIsWrittenHere() = runBlocking {
        both()
        b.write { "$it of b" }
        a.data.edit { updateNote(note(id)!!.copy(pinned = true)) }
        a.synced()
        // it comes while the text still rests here
        b.synced()
        assertTrue(b.data.edit { note(id)!! }.pinned)
        everywhere("First\n\nSecond of b")
        for (p in listOf(a, b)) assertTrue(p.data.edit { note(id)!! }.pinned)
        // changed on both, the later one stays, whichever goes first
        a.data.edit { updateNote(note(id)!!.copy(pinned = false, tags = listOf("a"))) }
        clock.advance(Duration.ofSeconds(1))
        b.data.edit { updateNote(note(id)!!.copy(tags = listOf("b"))) }
        a.write { "$it, then a" }
        b.synced()
        everywhere("First\n\nSecond of b, then a")
        for (p in listOf(a, b)) assertEquals(true to listOf("b"), p.data.edit { note(id)!! }.let { it.pinned to it.tags })
    }

    @Test fun theSameWordsWrittenOnBothAreThereOnce() = runBlocking {
        both()
        a.write { "$it!" }
        b.write { "$it!" }
        rest()
        a.synced()
        everywhere("First\n\nSecond!")
        assertEquals(emptyMap<String, List<String>>(), server.versions)
    }
}
