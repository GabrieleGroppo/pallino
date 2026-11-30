package com.gabriele.pallino.data.notes.local

import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.notes.NoteCursor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FileNoteCursorRepositoryTest {
    @get:Rule val folder = TemporaryFolder()
    private val file get() = File(folder.root, "note-cursors.json")
    private fun repository(kept: Int = 200) = FileNoteCursorRepository(file, kept, Dispatchers.Unconfined)
    private val a = NoteId("a")
    private val b = NoteId("b")

    @Test fun whereTheCursorWasLeftIsReadBackAfterTheAppWasClosed() = runTest {
        val cursors = repository()
        cursors.write(a, NoteCursor(120))
        cursors.write(b, NoteCursor(3, item = 4))
        cursors.write(a, NoteCursor(140))
        // by another repository, as after the app is closed
        val again = repository()
        assertEquals(NoteCursor(140), again.read(a))
        assertEquals(NoteCursor(3, item = 4), again.read(b))
        assertNull(again.read(NoteId("never")))
    }

    @Test fun onlyTheNotesWrittenInLastAreKept() = runTest {
        val cursors = repository(kept = 2)
        cursors.write(a, NoteCursor(1))
        cursors.write(b, NoteCursor(2))
        cursors.write(a, NoteCursor(3))
        cursors.write(NoteId("c"), NoteCursor(4))
        val again = repository(kept = 2)
        assertEquals(NoteCursor(3), again.read(a))
        assertNull(again.read(b))
        assertEquals(NoteCursor(4), again.read(NoteId("c")))
    }

    @Test fun aFileItCantReadIsLikeNone() = runTest {
        file.writeText("not json")
        assertNull(repository().read(a))
        file.writeText("""{"version":99,"notes":[{"id":"a","offset":3}]}""")
        assertNull(repository().read(a))
        // and writing starts it again
        repository().write(a, NoteCursor(5))
        assertEquals(NoteCursor(5), repository().read(a))
    }
}
