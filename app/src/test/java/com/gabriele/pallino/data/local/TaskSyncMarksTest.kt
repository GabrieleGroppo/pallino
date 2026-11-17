package com.gabriele.pallino.data.local

import androidx.test.core.app.ApplicationProvider
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.TaskId
import com.gabriele.pallino.data.account.MovingClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Duration
import java.time.Instant

/** What a change to the tasks leaves for the sync, and when a task last changed. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TaskSyncMarksTest {
    private val clock = MovingClock(Instant.parse("2026-11-17T10:00:00Z"))
    private val db = PallinoDatabase.inMemory(ApplicationProvider.getApplicationContext())
    private val data = RoomStore(db, clock, Dispatchers.Unconfined).also { it.prepare() }
    @After fun close() = db.close()

    private suspend fun row(id: TaskId) = data.editWithSync { _, dao -> dao.taskSync(listOf(id.value)).singleOrNull() }
    private suspend fun stamp(id: TaskId) = data.editWithSync { _, dao -> dao.tasks(listOf(id.value)).single().updatedAt }
    private suspend fun settled(id: TaskId, base: Long = 3) = data.editWithSync { _, dao ->
        dao.upsertTaskSync(listOf(dao.taskSync(listOf(id.value)).single().copy(pending = false, baseRevision = base)))
    }
    private suspend fun made(title: String = "Call Luca"): TaskId = data.edit { addTask(Task(TaskId.new(), spaces.first().id, title)).id }

    @Test fun aNewTaskGoesAndKnowsWhenItWasMade() = runBlocking {
        val id = made()
        assertTrue(row(id)!!.pending)
        assertEquals(clock.instant().toString(), stamp(id))
    }

    @Test fun aChangeMarksItAndMovingItInTheListDoesNot() = runBlocking {
        val id = made()
        settled(id)
        clock.advance(Duration.ofMinutes(5))
        // a new task at the top moves this one down: that isn't a change of it
        made("Other")
        assertTrue(!row(id)!!.pending)
        assertEquals("2026-11-17T10:00:00Z", stamp(id))
        data.edit { setDone(id) }
        row(id)!!.let { assertTrue(it.pending && it.updatedAt == "2026-11-17T10:05:00Z") }
        assertEquals("2026-11-17T10:05:00Z", stamp(id))
    }

    @Test fun aDeletionIsToldOnlyForATaskTheAccountHadAndBackFromTheTrashItGoesAgain() = runBlocking {
        val kept = made()
        val local = made("Never sent")
        settled(kept)
        val entries = data.edit { listOfNotNull(deleteTask(kept), deleteTask(local)) }
        row(kept)!!.let { assertTrue(it.pending && it.deletedAt != null) }
        assertEquals(null, row(local))
        data.edit { restoreAll(entries) }
        // from the revision of its deletion, which brings it back on the account
        row(kept)!!.let { assertTrue(it.pending && it.deletedAt == null && it.baseRevision == 3L) }
    }
}
