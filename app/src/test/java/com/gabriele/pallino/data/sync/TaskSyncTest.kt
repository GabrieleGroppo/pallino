package com.gabriele.pallino.data.sync

import androidx.test.core.app.ApplicationProvider
import com.gabriele.pallino.data.ME
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.Recurrence
import com.gabriele.pallino.data.Reminder
import com.gabriele.pallino.data.RepeatUnit
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.TaskId
import com.gabriele.pallino.data.account.CloudProfile
import com.gabriele.pallino.data.account.MemoryVault
import com.gabriele.pallino.data.account.MovingClock
import com.gabriele.pallino.data.account.local.SavedSession
import com.gabriele.pallino.data.account.remote.HttpCloudApi
import com.gabriele.pallino.data.account.remote.VaultCloudSession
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/**
 * Tasks between two phones of one account and a pallino-cloud of protocol 2 that keeps them ([ContentServer]): the
 * engine with the real HTTP adapter and Room in memory, as phase 4 of docs/CLOUD-PLAN.md asks.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TaskSyncTest {
    private val clock = MovingClock(Instant.parse("2026-11-17T10:00:00Z"))
    private val server = ContentServer(clock)
    private val opened = mutableListOf<PallinoDatabase>()
    private val far = Instant.parse("2027-01-01T00:00:00Z")
    private val signedIn = SavedSession("https://example.test", CloudProfile("a@example.test", "Ada", "Test", "id"), "token", far, "refresh", far)

    private inner class Phone {
        val db = PallinoDatabase.inMemory(ApplicationProvider.getApplicationContext()).also { opened += it }
        val data = RoomStore(db, clock, Dispatchers.Unconfined).also { it.prepare() }
        private val spaces = RoomSpaceSyncStore(data, clock)
        val store = RoomContentSyncStore(data, spaces)
        private val http = CloudHttp(server, Dispatchers.Unconfined)
        private val session = VaultCloudSession(HttpCloudApi(http), MemoryVault(signedIn), clock)
        val sync = CloudContentSyncRepository(session, HttpSyncApi(http), HttpSpacesApi(http), spaces, store,
            SseSpaceEvents(session, EventStream { error("not used") }, Dispatchers.Unconfined), CloudCapabilitiesRepository(session, HttpCapabilitiesApi(http)), clock)
        suspend fun tasks() = data.edit { tasks.toList() }
        suspend fun task(title: String) = data.edit { tasks.first { it.title == title } }
        suspend fun add(task: Task) = data.edit { addTask(task.copy(space = spaces.first().id)) }
        suspend fun synced() = assertEquals(SyncSpacesResult.Synced, sync.sync())
    }

    @After fun close() = opened.forEach { it.close() }

    private fun sentTasks() = server.syncs.flatMap { (it["tasks"] as? JsonArray).orEmpty() }.map { it.jsonObject }
    private fun JsonObject.str(key: String) = (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content

    @Test fun aTaskGoesUpWithAllItHasAndComesDownOnTheOtherPhone() = runBlocking {
        val a = Phone()
        a.synced()
        val made = a.add(
            Task(TaskId.new(), a.data.edit { spaces.first().id }, "Write chapter 2", desc = "With sources", day = LocalDate.of(2026, 11, 18),
                time = "5:00 PM", prio = 2, duration = Duration.ofMinutes(90), tags = listOf("thesis"), who = ME, location = "Library",
                reminders = listOf(Reminder.Before(30)), recurrence = Recurrence(RepeatUnit.Week)),
        )
        a.synced()
        val up = server.task(made.id.value)!!
        val data = up.getValue("data").jsonObject
        assertEquals("Write chapter 2", data.str("title"))
        assertEquals("2026-11-18", data.str("due"))
        // "me" never travels: this account's membership in the space does
        assertEquals(server.membership(up.str("space_id")!!), data.str("who"))
        val b = Phone()
        b.synced()
        val there = b.task("Write chapter 2")
        assertEquals(made.copy(space = there.space), there)
        assertEquals(SyncCheck.UpToDate, a.sync.check())
        assertEquals(SyncCheck.UpToDate, b.sync.check())
    }

    @Test fun parentsGoBeforeSubtasksAndALinkToANoteGoesWithIt() = runBlocking {
        val a = Phone()
        a.synced()
        // the note's text rests a while before it goes: the task linked to it waits for it
        val (note, parent) = a.data.edit {
            val n = addNote(Note(NoteId.new(), spaces.first().id, "Thesis", "chapter 2"))
            n to addTask(Task(TaskId.new(), spaces.first().id, "Write it", noteId = n.id))
        }
        val child = a.data.edit { addSubtask(parent.id, Task(TaskId.new(), spaces.first().id, "Sources"))!! }
        a.synced()
        assertTrue(sentTasks().isEmpty())
        clock.advance(Duration.ofMinutes(1))
        a.synced()
        val request = server.syncs.last { it["tasks"] != null }
        assertTrue((request["notes"] as JsonArray).any { it.jsonObject.str("id") == note.id.value })
        assertEquals(listOf(parent.id.value, child.id.value), request.getValue("tasks").jsonArray.map { it.jsonObject.str("id") })
        // nothing emptied on the account, nor here by its answer
        assertEquals(note.id.value, server.task(parent.id.value)!!.str("note_id"))
        assertEquals(parent.id.value, server.task(child.id.value)!!.str("parent_id"))
        assertEquals(note.id, a.task("Write it").noteId)
        assertEquals(parent.id, a.task("Sources").parentId)
        val b = Phone()
        b.synced()
        assertEquals(note.id, b.task("Write it").noteId)
        assertEquals(parent.id, b.task("Sources").parentId)
    }

    @Test fun aTaskCompletedOfflineArrivesAndTheLatestChangeWinsWhole() = runBlocking {
        val a = Phone()
        val b = Phone()
        a.synced()
        val t = a.add(Task(TaskId.new(), a.data.edit { spaces.first().id }, "Buy milk"))
        a.synced()
        b.synced()
        // a renames it first, b completes it later: b's change, the later, is the task
        clock.advance(Duration.ofMinutes(1))
        a.data.edit { updateTask(task(t.id)!!.copy(title = "Buy oat milk")) }
        clock.advance(Duration.ofMinutes(1))
        b.data.edit { setDone(t.id) }
        a.synced()
        b.synced()
        a.synced()
        for (phone in listOf(a, b)) {
            val there = phone.tasks().single()
            assertTrue(there.done)
            assertEquals("Buy milk", there.title)
        }
        assertEquals(SyncCheck.UpToDate, a.sync.check())
    }

    @Test fun aSubtaskWhoseParentWasDeletedElsewhereStaysWithoutAParent() = runBlocking {
        val a = Phone()
        a.synced()
        val parent = a.add(Task(TaskId.new(), a.data.edit { spaces.first().id }, "Trip"))
        a.data.edit { addSubtask(parent.id, Task(TaskId.new(), spaces.first().id, "Tickets")) }
        a.synced()
        server.deleteTask(parent.id.value)
        a.synced()
        assertEquals(listOf("Tickets"), a.tasks().map { it.title })
        assertNull(a.task("Tickets").parentId)
        // the parent is in the trash here, and the subtask isn't a change of this phone
        assertTrue(a.data.edit { trash.any { e -> e.tasks.any { it.title == "Trip" } } })
        assertFalse(a.store.tasksPending().first())
    }

    @Test fun aTaskDeletedHereGoesToTheOtherPhonesTrash() = runBlocking {
        val a = Phone()
        val b = Phone()
        a.synced()
        val t = a.add(Task(TaskId.new(), a.data.edit { spaces.first().id }, "Old"))
        a.synced()
        b.synced()
        a.data.edit { deleteTask(t.id) }
        a.synced()
        assertTrue(server.syncs.last().getValue("deleted").jsonArray.any { it.jsonObject.str("kind") == "task" && it.jsonObject.str("id") == t.id.value })
        b.synced()
        assertTrue(b.tasks().isEmpty())
        assertTrue(b.data.edit { trash.any { e -> e.tasks.any { it.title == "Old" } } })
        assertEquals(SyncCheck.UpToDate, b.sync.check())
    }

    @Test fun aTaskMadeWithoutSayingWhoIsForItsMakerOnTheAccountToo() = runBlocking {
        val a = Phone()
        val b = Phone()
        a.synced()
        val made = a.add(Task(TaskId.new(), a.data.edit { spaces.first().id }, "Call the plumber"))
        assertEquals(ME, made.who)
        a.synced()
        // "me" never travels: the membership in that space, which a space not shared has too
        val up = server.task(made.id.value)!!
        assertEquals(server.membership(up.str("space_id")!!), up.getValue("data").jsonObject.str("who"))
        b.synced()
        assertEquals(ME, b.task("Call the plumber").who)
        // one made on another client for nobody stays nobody's here
        server.putTask("6f0c0000-0000-4000-8000-0000000000c1", up.str("space_id")!!, buildJsonObject { put("schema", 1); put("title", "Anyone's"); put("who", "") })
        a.synced()
        assertEquals("", a.task("Anyone's").who)
    }

    @Test fun aTaskMadeBeforeItsSpaceIsOnTheAccountGoesUpInTheSameRound() = runBlocking {
        val a = Phone()
        val made = a.add(Task(TaskId.new(), a.data.edit { spaces.first().id }, "Made offline"))
        a.synced()
        assertEquals(ME, a.task("Made offline").who)
        assertEquals(server.membership(server.spaces.keys.single()), server.task(made.id.value)!!.getValue("data").jsonObject.str("who"))
    }

    @Test fun whoIsAMembershipOnTheAccountAndANameHere() = runBlocking {
        val a = Phone()
        a.synced()
        val space = server.spaces.keys.single()
        val anna = "6f0c0000-0000-4000-8000-00000000a11a"
        val gone = "6f0c0000-0000-4000-8000-00000000b0b0"
        server.addMember(space, anna, "Anna")
        a.synced()
        val t = a.add(Task(TaskId.new(), a.data.edit { spaces.first().id }, "Call the plumber", who = "Anna"))
        a.synced()
        assertEquals(anna, server.task(t.id.value)!!.getValue("data").jsonObject.str("who"))
        // from another client: one for this account, one for a membership this phone never heard of
        fun data(title: String, who: String) = buildJsonObject { put("schema", 1); put("title", title); put("who", who) }
        server.putTask("6f0c0000-0000-4000-8000-0000000000a1", space, data("Mine", server.membership(space)))
        server.putTask("6f0c0000-0000-4000-8000-0000000000a2", space, data("Someone's", gone))
        a.synced()
        assertEquals(ME, a.task("Mine").who)
        assertEquals("", a.task("Someone's").who)
        // completed here, it goes back with the membership it came with
        a.data.edit { setDone(tasks.first { it.title == "Someone's" }.id) }
        a.synced()
        assertEquals(gone, server.task("6f0c0000-0000-4000-8000-0000000000a2")!!.getValue("data").jsonObject.str("who"))
        assertTrue(server.task("6f0c0000-0000-4000-8000-0000000000a2")!!.getValue("data").jsonObject.getValue("done").jsonPrimitive.content.toBoolean())
    }

    @Test fun outOfASharedSpaceItsTasksOnTheAccountGoAndThoseOnlyHereGoToTheTrash() = runBlocking {
        val a = Phone()
        a.synced()
        a.data.edit { addSpace("Casa", 2) }
        a.synced()
        val casa = a.data.edit { spaces.first { it.name == "Casa" }.id }
        a.data.edit { addTask(Task(TaskId.new(), casa, "On the account")) }
        a.synced()
        // one more, which the account refuses: this account is out of its space by then
        a.data.edit { addTask(Task(TaskId.new(), casa, "Only here")) }
        server.lose(server.spaceNamed("Casa"))
        a.synced()
        assertTrue(a.data.edit { spaces.none { it.name == "Casa" } })
        assertTrue(a.tasks().none { it.space == casa })
        // what only this phone had goes to the trash, with the space and what else was in it
        val trashed = a.data.edit { trash.flatMap { it.tasks }.map { it.title } }
        assertTrue("Only here" in trashed)
        assertTrue(server.syncs.none { s -> (s["deleted"] as? JsonArray).orEmpty().any { it.jsonObject.str("kind") == "task" } })
        // nothing of them is left to tell the account
        assertEquals(0, a.data.editWithSync { _, dao -> dao.pendingTaskSync().size })
    }

    @Test fun anIdThatIsntAUuidGetsOneWithItsSubtasks() = runBlocking {
        val a = Phone()
        a.synced()
        a.data.edit {
            val p = addTask(Task(TaskId.new(), spaces.first().id, "Demo"))
            addSubtask(p.id, Task(TaskId.new(), spaces.first().id, "Demo step"))
            changeTaskId(p.id, TaskId("1"))
        }
        a.data.editWithSync { _, dao -> dao.clearTaskSync() }
        a.synced()
        val p = a.task("Demo")
        assertTrue(p.id.value != "1" && p.id.value.length == 36)
        assertEquals(p.id, a.task("Demo step").parentId)
        assertEquals(p.id.value, server.tasks().first { it.getValue("data").jsonObject.str("title") == "Demo step" }.str("parent_id"))
    }

    @Test fun manyTasksGoInRequestsOfTwoHundredAndArriveWhole() = runBlocking {
        val a = Phone()
        a.synced()
        a.data.edit { repeat(450) { addTask(Task(TaskId.new(), spaces.first().id, "Task $it")) } }
        a.synced()
        assertTrue(server.syncs.all { ((it["tasks"] as? JsonArray)?.size ?: 0) <= 200 })
        assertEquals(450, server.tasks().size)
        val b = Phone()
        b.synced()
        assertEquals(450, b.tasks().size)
        assertFalse(b.store.tasksPending().first())
    }

    @Test fun aServerWithoutTasksGetsNoneAndNothingWaits() = runBlocking {
        server.kinds = listOf("project", "note")
        val a = Phone()
        a.synced()
        a.add(Task(TaskId.new(), a.data.edit { spaces.first().id }, "Stays here"))
        a.synced()
        assertTrue(server.syncs.none { it.containsKey("tasks") })
        assertEquals(SyncCheck.UpToDate, a.sync.check())
    }
}
