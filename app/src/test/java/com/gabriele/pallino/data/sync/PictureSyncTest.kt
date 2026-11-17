package com.gabriele.pallino.data.sync

import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.account.CloudProfile
import com.gabriele.pallino.data.account.MemoryVault
import com.gabriele.pallino.data.account.MovingClock
import com.gabriele.pallino.data.account.local.SavedSession
import com.gabriele.pallino.data.account.remote.HttpCloudApi
import com.gabriele.pallino.data.account.remote.VaultCloudSession
import com.gabriele.pallino.data.attachments.local.LocalAttachmentRepository
import com.gabriele.pallino.data.blobs.BlobScheduler
import com.gabriele.pallino.data.blobs.BlobTransfer
import com.gabriele.pallino.data.blobs.local.RoomBlobStore
import com.gabriele.pallino.data.blobs.remote.CloudBlobRepository
import com.gabriele.pallino.data.blobs.remote.HttpBlobApi
import com.gabriele.pallino.data.local.PallinoDatabase
import com.gabriele.pallino.data.local.RoomStore
import com.gabriele.pallino.data.remote.CloudHttp
import com.gabriele.pallino.data.remote.EventStream
import com.gabriele.pallino.data.spaces.SyncSpacesResult
import com.gabriele.pallino.data.spaces.local.RoomSpaceSyncStore
import com.gabriele.pallino.data.spaces.remote.HttpSpacesApi
import com.gabriele.pallino.data.spaces.remote.SseSpaceEvents
import com.gabriele.pallino.data.sync.local.RoomContentSyncStore
import com.gabriele.pallino.data.sync.remote.CloudCapabilitiesRepository
import com.gabriele.pallino.data.sync.remote.CloudContentSyncRepository
import com.gabriele.pallino.data.sync.remote.HttpCapabilitiesApi
import com.gabriele.pallino.data.sync.remote.HttpSyncApi
import com.gabriele.pallino.logic.notes.imageLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import java.time.Duration
import java.time.Instant

/**
 * The pictures of the notes between two phones of one account and a pallino-cloud that keeps them ([ContentServer],
 * [BlobServer]): phase 5 of docs/CLOUD-PLAN.md. Each phone has its own database and its own folder of pictures.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PictureSyncTest {
    private val clock = MovingClock(Instant.parse("2026-11-17T10:00:00Z"))
    private val server = ContentServer(clock, blobs = true)
    private val blobServer = BlobServer(server)
    private val opened = mutableListOf<PallinoDatabase>()
    private val folders = Files.createTempDirectory("pictures").toFile()
    private val far = Instant.parse("2027-01-01T00:00:00Z")
    private val signedIn = SavedSession("https://example.test", CloudProfile("a@example.test", "Ada", "Test", "id"), "token", far, "refresh", far)

    private val png = ByteArrayOutputStream().also { Bitmap.createBitmap(4, 3, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    private val hash = MessageDigest.getInstance("SHA-256").digest(png).joinToString("") { "%02x".format(it) }
    private val file = "$hash.png"

    /** What the background was asked to do. */
    private class Asked : BlobScheduler {
        var now = 0
        var inAdvance = 0
        override fun enqueue() { now++ }
        override fun prefetch() { inAdvance++ }
        override fun cancel() = Unit
    }

    private inner class Phone(name: String) {
        private val context = object : ContextWrapper(ApplicationProvider.getApplicationContext<Context>()) {
            override fun getFilesDir() = File(folders, name).also { it.mkdirs() }
        }
        val db = PallinoDatabase.inMemory(ApplicationProvider.getApplicationContext()).also { opened += it }
        val data = RoomStore(db, clock, Dispatchers.Unconfined).also { it.prepare() }
        private val spaces = RoomSpaceSyncStore(data, clock)
        val store = RoomContentSyncStore(data, spaces)
        private val http = CloudHttp(server, Dispatchers.Unconfined)
        private val session = VaultCloudSession(HttpCloudApi(http), MemoryVault(signedIn), clock)
        private val capabilities = CloudCapabilitiesRepository(session, HttpCapabilitiesApi(http))
        val sync = CloudContentSyncRepository(session, HttpSyncApi(http), HttpSpacesApi(http), spaces, store,
            SseSpaceEvents(session, EventStream { error("not used") }, Dispatchers.Unconfined), capabilities, clock)
        val attachments = LocalAttachmentRepository(context, data, clock, Dispatchers.Unconfined)
        val asked = Asked()
        val blobs = CloudBlobRepository(session, HttpBlobApi(blobServer, Dispatchers.Unconfined), RoomBlobStore(data, clock), attachments, capabilities, asked, Dispatchers.Unconfined)
        suspend fun synced() = assertEquals(SyncSpacesResult.Synced, sync.sync())
        suspend fun space() = data.edit { spaces.first().id }
        suspend fun note(title: String) = data.edit { notes.first { it.title == title } }
        /** A note with the picture, as Add a picture makes it: the file kept, then the note written. */
        suspend fun writeWithPicture(title: String): Note {
            assertTrue(attachments.addFile(file, png))
            return data.edit { addNote(Note(NoteId.new(), spaces.first().id, title, "At the sea\n\n" + imageLine(file, "Micio"))) }
        }
    }

    @After fun close() {
        opened.forEach { it.close() }
        folders.deleteRecursively()
    }

    private fun sentNotes() = server.syncs.flatMap { (it["notes"] as? JsonArray).orEmpty() }.map { it.jsonObject }

    @Test fun aPictureGoesBeforeItsNoteAndComesToTheOtherPhoneWhenTheNoteIsOpened() = runBlocking {
        val a = Phone("a")
        a.synced()
        a.writeWithPicture("Holidays")
        // it waits to go, and goes on its own, before the note's text has rested
        assertTrue(a.blobs.observeWaiting().first().transfers)
        assertEquals(BlobTransfer.Done, a.blobs.transfer())
        val space = server.spaces.keys.single()
        assertTrue(blobServer.holds(space, hash))
        assertFalse(a.blobs.observeWaiting().first().transfers)
        clock.advance(Duration.ofMinutes(1))
        a.synced()
        // the text declares it, with its size, and the account has it
        val declared = (sentNotes().last().getValue("text").jsonObject.getValue("blobs") as JsonArray).single().jsonObject
        assertEquals(file, declared.getValue("file").jsonPrimitive.content)
        assertEquals(4, declared.getValue("w").jsonPrimitive.content.toInt())
        assertTrue(server.answers.last().getValue("outcomes").toString().let { "missing_blobs" !in it })

        val b = Phone("b")
        b.synced()
        val note = b.note("Holidays")
        // its room is kept from what the note declared, until it comes
        val before = b.blobs.observePictures(listOf(file)).first().getValue(file)
        assertFalse(before.here)
        assertEquals(4 to 3, before.width to before.height)
        // nothing is downloaded until a note shows it
        assertFalse(b.blobs.observeWaiting().first().transfers)
        b.blobs.request(note.space, listOf(file))
        assertEquals(1, b.asked.now)
        assertTrue(b.blobs.observeWaiting().first().transfers)
        assertEquals(BlobTransfer.Done, b.blobs.transfer())
        assertTrue(b.blobs.observePictures(listOf(file)).first().getValue(file).here)
        assertTrue(b.attachments.location(file).readBytes().contentEquals(png))
        // and it isn't sent back up: the space has it
        blobServer.puts.clear()
        assertEquals(BlobTransfer.Done, b.blobs.transfer())
        assertTrue(blobServer.puts.isEmpty())
    }

    @Test fun aPictureTheAccountIsMissingGoesAgain() = runBlocking {
        val a = Phone("a")
        a.synced()
        val n = a.writeWithPicture("Holidays")
        assertEquals(BlobTransfer.Done, a.blobs.transfer())
        clock.advance(Duration.ofMinutes(1))
        a.synced()
        // the space loses it; the next text that shows it hears so (missing_blobs)
        blobServer.forget(server.spaces.keys.single(), hash)
        a.data.edit { updateNote(note(n.id)!!.copy(body = note(n.id)!!.body + "\nMore")) }
        clock.advance(Duration.ofMinutes(1))
        a.synced()
        assertTrue(server.answers.last().getValue("outcomes").toString().contains("missing_blobs"))
        assertTrue(a.blobs.observeWaiting().first().transfers)
        assertEquals(BlobTransfer.Done, a.blobs.transfer())
        assertTrue(blobServer.holds(server.spaces.keys.single(), hash))
    }

    @Test fun aPictureTheAccountWontTakeIsSetAsideAndOneNotThereYetIsAskedAgain() = runBlocking {
        val a = Phone("a")
        val b = Phone("b")
        a.synced()
        blobServer.maxBytes = 10
        a.writeWithPicture("Holidays")
        assertEquals(BlobTransfer.Done, a.blobs.transfer())
        assertEquals(1, blobServer.puts.size)
        // not tried again
        assertFalse(a.blobs.observeWaiting().first().transfers)
        assertEquals(BlobTransfer.Done, a.blobs.transfer())
        assertEquals(1, blobServer.puts.size)
        clock.advance(Duration.ofMinutes(1))
        a.synced()
        b.synced()
        // the other phone asks, and the account hasn't it: later, and only while asked
        b.blobs.request(b.space(), listOf(file))
        assertEquals(BlobTransfer.Retry, b.blobs.transfer())
        assertFalse(b.blobs.observePictures(listOf(file)).first().getValue(file).here)
        assertFalse(b.blobs.observeWaiting().first().transfers)
        // the note shown again asks again
        blobServer.maxBytes = 10L shl 20
        assertEquals(BlobTransfer.Done, a.blobs.transfer())
        a.data.editWithSync { _, dao -> dao.clearBlobSync() }
        assertEquals(BlobTransfer.Done, a.blobs.transfer())
        b.blobs.request(b.space(), listOf(file))
        assertTrue(b.blobs.observeWaiting().first().transfers)
        assertEquals(BlobTransfer.Done, b.blobs.transfer())
        assertTrue(b.blobs.observePictures(listOf(file)).first().getValue(file).here)
    }

    @Test fun inAdvanceEveryPictureComesWithoutAsking() = runBlocking {
        val a = Phone("a")
        a.synced()
        a.writeWithPicture("Holidays")
        assertEquals(BlobTransfer.Done, a.blobs.transfer())
        clock.advance(Duration.ofMinutes(1))
        a.synced()
        val b = Phone("b")
        b.synced()
        assertFalse(b.blobs.observeWaiting().first().prefetch)
        b.blobs.setPrefetch(true)
        assertEquals(1, b.asked.inAdvance)
        assertTrue(b.blobs.observeWaiting().first().prefetch)
        assertEquals(BlobTransfer.Done, b.blobs.transfer(everything = true))
        assertTrue(b.blobs.observePictures(listOf(file)).first().getValue(file).here)
        assertFalse(b.blobs.observeWaiting().first().prefetch)
    }

    @Test fun aServerWithoutPicturesIsLeftAloneAndItsNotesStillGo() = runBlocking {
        server.blobs = false
        val a = Phone("a")
        a.synced()
        a.writeWithPicture("Holidays")
        assertFalse(a.blobs.observeAvailable().first())
        assertFalse(a.blobs.observeWaiting().first().transfers)
        assertEquals(BlobTransfer.Done, a.blobs.transfer())
        assertTrue(blobServer.puts.isEmpty())
        clock.advance(Duration.ofMinutes(1))
        a.synced()
        assertEquals(1, sentNotes().size)
    }

    private fun JsonObject.str(key: String) = this[key]?.jsonPrimitive?.content
}
