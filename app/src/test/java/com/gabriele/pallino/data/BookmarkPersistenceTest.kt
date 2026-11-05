package com.gabriele.pallino.data

import com.gabriele.pallino.AppContainer
import com.gabriele.pallino.data.bookmarks.BookmarkPreview
import com.gabriele.pallino.data.local.RoomStore
import com.gabriele.pallino.logic.bookmarks.BookmarkMarkdown
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BookmarkPersistenceTest {
    @Test fun roomBackupArchiveAndTrashKeepTheWholeBookmark() = runBlocking {
        val data = TestData()
        val c = data.container
        val space = c.spaces.observeSpaces().first().first().id
        val preview = BookmarkPreview("https://example.org/?q=1&next=2#section", "Saved #page &web", "A #web description &project", "https://example.org/image?a=&photo#fragment")
        val markdown = BookmarkMarkdown.write(preview, "My thoughts #reading &Research")
        val added = c.notes.add(Note(NoteId.new(), space, preview.title, markdown, type = NoteType.Bookmark))
        assertEquals(preview, BookmarkMarkdown.read(added.body))
        assertEquals(preview.title, added.title)
        assertEquals(listOf("reading"), added.tags)
        assertEquals("Research", c.projects.observeProjects().first().single().name)
        val again = AppContainer(RoomStore(data.database, io = Dispatchers.Unconfined), FakeAccountRepository())
        assertEquals(added, again.notes.observeNotes().first().single())
        val backup = c.transfer.exportBackup()
        assertEquals(8, org.json.JSONObject(backup).getInt("version"))
        assertEquals(added, Backup.read(backup).notes.single())
        c.notes.archive(added.id)
        assertTrue(c.notes.observeNotes().first().single().archived)
        val trash = c.notes.delete(added.id)!!
        assertTrue(c.notes.observeNotes().first().isEmpty())
        assertTrue(c.trash.restore(trash))
        val restored = c.notes.observeNotes().first().single()
        assertEquals(added.body, restored.body)
        assertEquals(NoteType.Bookmark, restored.type)
        assertTrue(restored.archived)
    }

    @Test fun versionEightFixtureAndEarlierNotesRemainReadable() {
        val fixture = javaClass.getResource("/bookmarks/backup-v8.json")!!.readText()
        val note = Backup.read(fixture).notes.single()
        assertEquals(NoteType.Bookmark, note.type)
        assertEquals("https://example.org/article", BookmarkMarkdown.read(note.body)!!.url)
        val older = org.json.JSONObject(fixture).put("version", 7)
        older.getJSONArray("notes").getJSONObject(0).remove("type")
        assertEquals(NoteType.Note, Backup.read(older.toString()).notes.single().type)
    }
}
