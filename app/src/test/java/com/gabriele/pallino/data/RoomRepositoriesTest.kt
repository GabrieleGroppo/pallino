package com.gabriele.pallino.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.gabriele.pallino.AppContainer
import com.gabriele.pallino.data.local.PallinoDatabase
import com.gabriele.pallino.data.local.RoomStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The repositories write to the Room database and see what is in it; the app started again finds it there. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RoomRepositoriesTest {
    @Test fun repositoriesWriteToAndObserveTheDatabase() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = PallinoDatabase.open(context)
        val container = AppContainer(RoomStore(db).also { it.prepare() }, FakeAccountRepository())
        val space = container.spaces.observeSpaces().first().first()
        val task = container.tasks.add(Task(TaskId.new(), space.id, "Room task"))
        val note = container.notes.add(Note(NoteId.new(), space.id, "Room note", "Kept"))
        container.settings.recordSearch("shared")
        val seen = container.observeSearchData().first { it.tasks.isNotEmpty() && it.notes.isNotEmpty() && it.preferences.recentSearches.isNotEmpty() }
        assertEquals(listOf(task), seen.tasks)
        assertEquals(listOf(note), seen.notes)
        assertEquals(listOf(space), seen.spaces)
        assertEquals(listOf("shared"), seen.preferences.recentSearches)
        container.tasks.update(task.copy(title = "Edited"))
        assertEquals("Edited", container.tasks.observeTasks().first { it.single().title == "Edited" }.single().title)
        db.close()
        // the app started again, on the same file
        val again = AppContainer(RoomStore(PallinoDatabase.open(context)), FakeAccountRepository())
        assertEquals("Edited", again.tasks.observeTasks().first().single().title)
        assertEquals(listOf(note), again.notes.observeNotes().first())
        assertEquals(listOf("shared"), again.settings.observeSearchPreferences().first().recentSearches)
    }

    @Test fun aDeletedTaskComesBackWithTheEntryItsDeletionReturned() = runBlocking {
        val data = TestData()
        val c = data.container
        val space = c.spaces.observeSpaces().first().first()
        val task = c.tasks.add(Task(TaskId.new(), space.id, "Undo me"))
        val entry = c.tasks.delete(task.id)!!
        assertTrue(c.tasks.observeTasks().first().none { it.id == task.id })
        assertTrue(c.trash.restore(entry))
        assertEquals(listOf("Undo me"), c.tasks.observeTasks().first().map { it.title })
    }
}
