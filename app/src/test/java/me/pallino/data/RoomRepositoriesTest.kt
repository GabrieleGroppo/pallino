package me.pallino.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import me.pallino.AppContainer
import me.pallino.data.local.PallinoDatabase
import me.pallino.data.local.RoomStore
import me.pallino.data.projects.AddProjectResult
import me.pallino.data.settings.TaskGrouping
import me.pallino.data.spaces.AddSpaceResult
import me.pallino.data.spaces.MAX_SPACES
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** The repositories write to the Room database and see what is in it; the app started again finds it there. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RoomRepositoriesTest {
    @Test fun repositoriesWriteToAndObserveTheDatabase() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = PallinoDatabase.open(context, mainThreadQueries = true)
        val readings = Executors.newCachedThreadPool()
        val container = AppContainer(RoomStore(db, io = readings.asCoroutineDispatcher()).also { it.prepare() }, FakeAccountRepository())
        val space = container.spaces.observeSpaces().first().first()
        val task = container.tasks.add(Task(TaskId.new(), space.id, "Room task"))
        val note = container.notes.add(Note(NoteId.new(), space.id, "Room note", "Kept"))
        assertEquals(TaskGrouping.Day, container.settings.observeTasksPreferences().first().grouping)
        container.settings.setTaskGrouping(TaskGrouping.Project)
        assertEquals(listOf(task), container.tasks.observeTasks().first { it.isNotEmpty() })
        assertEquals(listOf(note), container.notes.observeNotes().first { it.isNotEmpty() })
        container.tasks.update(task.copy(title = "Edited"))
        assertEquals("Edited", container.tasks.observeTasks().first { it.single().title == "Edited" }.single().title)
        // The first start ends, and its readings with it. RoomStore goes on reading for 5 s after its last observer, and
        // Room's close() doesn't wait for a runInTransaction: a reading caught halfway would keep its BEGIN IMMEDIATE on
        // the closed connection for good, and the next start would find the file locked (SQLITE_BUSY).
        readings.shutdown()
        assertTrue(readings.awaitTermination(30, TimeUnit.SECONDS))
        db.close()
        // the app started again, on the same file
        val again = AppContainer(RoomStore(PallinoDatabase.open(context)), FakeAccountRepository())
        assertEquals("Edited", again.tasks.observeTasks().first().single().title)
        assertEquals(listOf(note), again.notes.observeNotes().first())
        assertEquals(TaskGrouping.Project, again.settings.observeTasksPreferences().first().grouping)
    }

    @Test fun theRepositoriesWaitUntilTheDatabaseIsOpen() = runBlocking {
        val opened = CompletableDeferred<Unit>()
        val db = PallinoDatabase.inMemory(ApplicationProvider.getApplicationContext())
        val store = RoomStore(db, io = Dispatchers.IO, opened = opened)
        val c = AppContainer(store, FakeAccountRepository())
        val spaces = async(Dispatchers.IO) { c.spaces.getSpaces() }
        val first = async(Dispatchers.IO) { c.settings.observeSettings().first() }
        delay(200)
        assertFalse(spaces.isCompleted || first.isCompleted)
        // as the app does on I/O as it starts
        store.prepare()
        opened.complete(Unit)
        assertEquals(listOf("Personal"), spaces.await().map { it.name })
        assertFalse(first.await().hasUser)
    }

    @Test fun theAppsDatabaseRefusesTheMainThread() {
        val db = PallinoDatabase.open(ApplicationProvider.getApplicationContext())
        assertThrows(IllegalStateException::class.java) { db.data().settings() }
        db.close()
    }

    @Test fun anOldBackupWithALinkToNothingIsRestoredAndAddedWithoutIt() = runBlocking {
        val c = TestData().container
        val space = c.spaces.getSpaces().single()
        val note = Note(NoteId.new(), space.id, "Kept", "text")
        val tasks = listOf(
            Task(TaskId.new(), space.id, "Linked", noteId = note.id),
            Task(TaskId.new(), space.id, "To a note that isn't there", noteId = NoteId.new()),
            Task(TaskId.new(), space.id, "Under a task that isn't there", parentId = TaskId.new()),
        )
        val backup = Backup.Contents(tasks, listOf(note), null, "", listOf(space))
        c.transfer.restoreBackup(backup)
        assertEquals(listOf(note.id, null, null), c.tasks.getTasks().map { it.noteId })
        assertTrue(c.tasks.getTasks().all { it.parentId == null })
        // added to what is here: the same tasks, already here without the links, aren't added again
        c.transfer.importBackup(backup)
        assertEquals(3, c.tasks.getTasks().size)
        assertEquals(note.id, c.tasks.getTasks().single { it.title == "Linked" }.noteId)
    }

    @Test fun aReadOnceRightAfterAWriteSeesIt() = runBlocking {
        val c = TestData().container
        val space = c.spaces.getSpaces().single()
        assertEquals(c.spaces.observeSpaces().first(), c.spaces.getSpaces())
        val task = c.tasks.add(Task(TaskId.new(), space.id, "Once"))
        assertEquals(listOf(task), c.tasks.getTasks())
        c.tasks.update(task.copy(title = "Twice"))
        assertEquals("Twice", c.tasks.getTask(task.id)!!.title)
        assertNull(c.tasks.getTask(TaskId.new()))
        val note = c.notes.add(Note(NoteId.new(), space.id, "Read", "whole"))
        assertEquals(listOf(note), c.notes.getNotes())
        val project = (c.projects.add(space.id, "Thesis") as AddProjectResult.Added).project
        assertEquals(listOf(project), c.projects.getProjects())
        c.settings.updateSettings { it.copy(firstName = "Ada") }
        assertEquals("Ada", c.settings.getSettings().firstName)
    }

    @Test fun atMostFiveSpacesAreMadeAndTheTrashStillGivesOneBack() = runBlocking {
        val c = TestData().container
        assertEquals(1, c.spaces.observeSpaces().first().size)
        val made = (2..MAX_SPACES).map { c.spaces.add("Space $it", 0) }
        assertTrue(made.all { it is AddSpaceResult.Added })
        assertEquals(AddSpaceResult.Full, c.spaces.add("Sixth", 0))
        assertEquals(MAX_SPACES, c.spaces.observeSpaces().first().size)
        // a space deleted and then replaced comes back from the trash all the same: nothing is lost
        val gone = (made.last() as AddSpaceResult.Added).id
        val entry = c.spaces.delete(gone, moveTo = null)!!
        assertTrue(c.spaces.add("In its place", 0) is AddSpaceResult.Added)
        assertTrue(c.trash.restore(entry))
        assertEquals(MAX_SPACES + 1, c.spaces.observeSpaces().first().size)
        assertEquals(AddSpaceResult.Full, c.spaces.add("Seventh", 0))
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
    @Test fun aiPreferencesPersistAndLegacyDefaultsRemainOff() = runBlocking {
        val data = TestData()
        val settings = data.container.settings
        assertEquals(me.pallino.data.ai.AiMode.Off, settings.observeSettings().first().aiMode)
        assertEquals(null, settings.observeSettings().first().aiEngine(me.pallino.data.ai.AiStep.TaskExtraction))
        // the only service there was before there were two
        assertEquals(me.pallino.data.ai.CloudAi.Google, settings.observeSettings().first().cloudAi)
        settings.updateSettings {
            it.copy(aiMode = me.pallino.data.ai.AiMode.Cloud, cloudAi = me.pallino.data.ai.CloudAi.Mistral)
        }
        val again = AppContainer(RoomStore(data.database), FakeAccountRepository())
        val reread = again.settings.observeSettings().first()
        assertEquals(me.pallino.data.ai.AiMode.Cloud, reread.aiMode)
        assertEquals(me.pallino.data.ai.AiEngine.Cloud(me.pallino.data.ai.CloudAi.Mistral), reread.aiEngine(me.pallino.data.ai.AiStep.TaskExtraction))
        val restored = Backup.read(data.container.transfer.exportBackup())
        assertEquals("Cloud", restored.settings!!["aiMode"])
        assertEquals("Mistral", restored.settings["cloudAi"])
        // as earlier versions read it: AI extraction, every step in the cloud
        assertEquals("Ai", restored.settings["extractionMode"])
        assertEquals("TaskExtraction,PhotoText", restored.settings["aiCloudSteps"])
    }

    @Test fun aiPreferencesOfEarlierVersionsBecomeOneChoice() = runBlocking {
        val data = TestData()
        val exported = data.container.transfer.exportBackup()
        fun backup(change: org.json.JSONObject.() -> Unit) =
            Backup.read(org.json.JSONObject(exported).apply { getJSONObject("settings").apply { remove("aiMode") }.change() }.toString())
        suspend fun mode() = data.container.settings.observeSettings().first().aiMode
        // "LocalAi" from the first builds with AI, a step sent to the cloud (one this version doesn't know isn't one)
        data.container.transfer.restoreBackup(backup { put("extractionMode", "LocalAi"); put("aiCloudSteps", "Summary,TaskExtraction") })
        assertEquals(me.pallino.data.ai.AiMode.Cloud, mode())
        data.container.transfer.restoreBackup(backup { put("extractionMode", "LocalAi"); put("aiCloudSteps", "Summary") })
        assertEquals(me.pallino.data.ai.AiMode.Off, mode())
        // tidying every task saved, on the phone
        data.container.transfer.restoreBackup(backup { put("extractionMode", "Rules"); put("aiCloudSteps", ""); put("tidyOnSave", "true") })
        assertEquals(me.pallino.data.ai.AiMode.Off, mode())
        // a backup from before cloud AI, with the rules
        data.container.transfer.restoreBackup(backup { remove("aiCloudSteps"); put("extractionMode", "Rules"); put("tidyOnSave", "false") })
        assertEquals(me.pallino.data.ai.AiMode.Off, mode())
    }

    /** The models on the phone are gone since 0.32: whoever used them goes on with the rules, not with the cloud. */
    @Test fun aiOnThePhoneBecomesOffAndNothingGoesToTheCloudByItself() = runBlocking {
        val data = TestData()
        val exported = data.container.transfer.exportBackup()
        // as 0.31 left it, with a service of the cloud picked before; the steps too, though 0.31 emptied them
        listOf("", "TaskExtraction,PhotoText").forEach { steps ->
            data.container.transfer.restoreBackup(Backup.read(org.json.JSONObject(exported).apply {
                getJSONObject("settings").put("aiMode", "OnDevice").put("extractionMode", "Ai").put("localModel", "Qwen3Small").put("cloudAi", "Mistral").put("aiCloudSteps", steps)
            }.toString()))
            val settings = data.container.settings.observeSettings().first()
            assertEquals(me.pallino.data.ai.AiMode.Off, settings.aiMode)
            assertEquals(null, settings.aiEngine(me.pallino.data.ai.AiStep.TaskExtraction))
            assertEquals(me.pallino.data.ai.AiEngine.OnDevice, settings.aiEngine(me.pallino.data.ai.AiStep.PhotoText))
        }
    }

}
