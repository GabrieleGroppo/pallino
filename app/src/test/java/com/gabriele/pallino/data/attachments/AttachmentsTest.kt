package com.gabriele.pallino.data.attachments

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.TestData
import com.gabriele.pallino.data.attachments.local.LocalAttachmentRepository
import com.gabriele.pallino.data.editor
import com.gabriele.pallino.data.local.RoomPersistence
import com.gabriele.pallino.data.local.RoomStore
import com.gabriele.pallino.data.sid
import com.gabriele.pallino.logic.notes.imageLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

/** The pictures of the notes on the phone: kept by their hash, measured, and forgotten only when nothing shows them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AttachmentsTest {
    private class Moving(var now: Instant) : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId?): Clock = this
        override fun instant(): Instant = now
    }

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val data = TestData()
    private val clock = Moving(Instant.parse("2026-11-01T10:00:00Z"))
    private val repo = LocalAttachmentRepository(context, RoomStore(data.database, clock, Dispatchers.Unconfined), clock, Dispatchers.Unconfined)

    private val png = ByteArrayOutputStream().also { Bitmap.createBitmap(4, 3, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    private val file = MessageDigest.getInstance("SHA-256").digest(png).joinToString("") { "%02x".format(it) } + ".png"

    @Test
    fun aFileIsKeptOnlyUnderItsOwnHash() = runBlocking {
        assertFalse(repo.addFile("0".repeat(64) + ".png", png))
        assertTrue(repo.addFile(file, png))
        assertTrue(repo.location(file).isFile)
        assertEquals(mapOf(file to Picture(file, 4, 3)), repo.sizes(listOf(file)))
    }

    @Test
    fun aPictureGoesOnlyWhenNoNoteAndNoTrashEntryShowsIt() = runBlocking {
        repo.addFile(file, png)
        val store = editor(RoomPersistence(data.database), clock)
        val note = store.addNote(Note(NoteId(""), sid(0), "Al mare", imageLine(file, "Micio")))
        clock.now = clock.now.plus(Duration.ofDays(5))
        assertEquals(0, repo.forgetUnused())
        // in the trash, it may come back with its picture
        editor(RoomPersistence(data.database), clock).deleteNote(note.id)
        assertEquals(0, repo.forgetUnused())
        editor(RoomPersistence(data.database), clock).emptyTrash()
        assertEquals(1, repo.forgetUnused())
        assertFalse(repo.location(file).exists())
    }

    @Test
    fun aPictureJustAddedStaysAFewDaysEvenIfNothingShowsItYet() = runBlocking {
        repo.addFile(file, png)
        clock.now = clock.now.plus(Duration.ofDays(1))
        assertEquals(0, repo.forgetUnused())
        assertTrue(repo.location(file).isFile)
    }
}
