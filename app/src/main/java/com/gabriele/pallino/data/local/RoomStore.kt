package com.gabriele.pallino.data.local

import androidx.room.withTransaction
import com.gabriele.pallino.data.DataEditor
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.Persistence
import com.gabriele.pallino.data.Place
import com.gabriele.pallino.data.Project
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.Trashed
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.withContext
import java.time.Clock

/**
 * The Room database as the repositories use it. A change runs in one transaction: the data is loaded with the app's
 * rules ([DataEditor]), the operation applied, and only the rows that changed are written. What the repositories
 * observe is read again from the database after every change to its tables; one reading is shared by all of them.
 * Nothing is kept in memory between changes.
 */
class RoomStore(
    private val db: PallinoDatabase,
    private val clock: Clock = Clock.systemDefaultZone(),
    /** Where the readings run (tests read at once, on the calling thread). */
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val scope = CoroutineScope(SupervisorJob() + io)

    /** Brings a new database to its first state (the Personal space, the rules' fixes), once, before anything reads it. */
    fun prepare() = db.runInTransaction { DataEditor(RoomPersistence(db, clock), clock) }

    /** Applies [change] in one transaction, off the main thread; returns what it returns. */
    suspend fun <R> edit(change: DataEditor.() -> R): R = db.withTransaction { DataEditor(RoomPersistence(db, clock), clock).change() }

    /**
     * [change] with the DAO too, in one transaction: the sync with Pallino Cloud applies what the account has with the
     * app's rules, then writes its own bookkeeping (space_sync, meta) over what the change marked.
     */
    suspend fun <R> editWithSync(change: (DataEditor, DataDao) -> R): R =
        db.withTransaction { change(DataEditor(RoomPersistence(db, clock), clock), db.data()) }

    /** Whether a space change hasn't reached the account yet; emits again after every change to the spaces. */
    fun observeSpacesToSync(): Flow<Boolean> = db.data().observeSpacesToSync()

    fun observeProjectsToSync(): Flow<Boolean> = db.data().observeProjectsToSync()

    fun observeMeta(key: String): Flow<String?> = db.data().observeMeta(key)

    /** Everything as stored, read in one transaction; read only: what it would save goes nowhere. */
    private fun read(): DataEditor = db.runInTransaction<DataEditor> { DataEditor(ReadOnly(RoomPersistence(db, clock)), clock) }

    /** The reading after every change, shared by every observer. */
    private val changes: Flow<DataEditor> = db.invalidationTracker.createFlow(*TABLES)
        .map { read() }
        .flowOn(io)
        .shareIn(scope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    /**
     * [project] of the data as it is, again after every change that alters it. Each observer starts from a reading of
     * its own, so that what is read right after a change (a rename, then its name) already has it; then it follows
     * the shared readings, leaving out the one it finds there when it starts.
     */
    fun <R> observe(project: DataEditor.() -> R): Flow<R> = flow {
        emit(withContext(io) { read() }.project())
        emitAll(changes.drop(1).map { it.project() })
    }.distinctUntilChanged()

    /** Reads with no writes: a [Persistence] whose saves are dropped. */
    private class ReadOnly(private val p: Persistence) : Persistence by p {
        override fun saveTasks(tasks: List<Task>) = Unit
        override fun saveNotes(notes: List<Note>) = Unit
        override fun setSetting(key: String, value: String) = Unit
        override fun clearSettings() = Unit
        override fun saveSpaces(spaces: List<Space>) = Unit
        override fun saveProjects(projects: List<Project>) = Unit
        override fun savePlaces(places: List<Place>) = Unit
        override fun saveTrash(trash: List<Trashed>) = Unit
    }

    private companion object {
        val TABLES = arrayOf(
            "spaces", "people", "projects", "places", "notes", "note_tags", "tasks", "task_tags", "task_reminders", "trash", "settings",
        )
    }
}
