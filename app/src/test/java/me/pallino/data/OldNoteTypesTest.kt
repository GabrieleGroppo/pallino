package me.pallino.data

import me.pallino.logic.parseNoteMarkdown
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Files written with the types that went ("list", "bookmark") stay importable: a note, its text as it was. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OldNoteTypesTest {
    @Test fun aVersion8BackupWithABookmarkReadsAsANoteWithItsText() {
        val fixture = javaClass.getResource("/old-note-types/backup-v8.json")!!.readText()
        val note = Backup.read(fixture).notes.single()
        assertEquals(NoteType.Note, note.type)
        assertEquals("Saved article", note.title)
        assertEquals(listOf("reading"), note.tags)
        assertEquals(
            "[Saved article](<https://example.org/article> \"bookmark\")\n![Preview](<https://example.org/cover.jpg>)\n> An article to read.\n\n#reading",
            note.body,
        )
    }

    @Test fun aFileOfAListOrABookmarkIsReadAsANote() {
        listOf("list" to "- [ ] milk\n- [x] bread", "bookmark" to "[Page](<https://example.org> \"bookmark\")").forEach { (type, body) ->
            val read = parseNoteMarkdown("---\ntitle: Kept\ntype: $type\n---\n\n$body\n")
            assertEquals(NoteType.Note, read.type)
            assertEquals("Kept", read.title)
            assertEquals(body, read.body)
        }
    }
}
