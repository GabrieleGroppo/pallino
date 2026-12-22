package me.pallino.data.local

import androidx.room.InvalidationTracker
import androidx.room.withTransaction
import me.pallino.logic.notes.joinedNote
import me.pallino.data.DataEditor
import me.pallino.data.Note
import me.pallino.data.Persistence
import me.pallino.data.Place
import me.pallino.data.Project
import me.pallino.data.Space
import me.pallino.data.Task
import me.pallino.data.NoteId
import me.pallino.data.SpaceId
import me.pallino.data.Trashed
import me.pallino.logic.notes.imageHash
import me.pallino.logic.notes.imageFiles
import me.pallino.data.TrashCodec
import me.pallino.data.notes.NoteHeader
import me.pallino.data.updatedNote
import me.pallino.logic.notes.NOTE_DERIVED_VERSION
import me.pallino.logic.notes.noteDerived
import kotlinx.coroutines.yield
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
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
import kotlinx.coroutines.flow.withIndex
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Clock
import java.util.concurrent.atomic.AtomicLong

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
    /**
     * Done once the database can be used: the app opens it off the main thread as it starts (the old database
     * imported, Room's migrations, [prepare]), and every read and write here waits for it. Open at once by default.
     */
    private val opened: Deferred<Unit> = CompletableDeferred(Unit),
) {
    private val scope = CoroutineScope(SupervisorJob() + io)

    /**
     * Counts the changes: a reading made at one count is still the data while the count stays. Every write here adds
     * one before it returns; Room's tracker adds one for what is written elsewhere.
     */
    private val changeCount = AtomicLong()
    private val readingLock = Mutex()
    private var lastReading: Pair<Long, DataEditor>? = null

    private val openLock = Mutex()
    @Volatile private var counting = false

    /**
     * Waits for [opened], then, the first time, has Room's tracker count what is written elsewhere. Adding a tracker
     * observer opens the database (and runs its migrations) on the thread that adds it: here, [io], never the main one.
     */
    private suspend fun open() = withContext(io) {
        opened.await()
        if (!counting) openLock.withLock {
            if (!counting) {
                db.invalidationTracker.addObserver(object : InvalidationTracker.Observer(TABLES) {
                    override fun onInvalidated(tables: Set<String>) {
                        changeCount.incrementAndGet()
                    }
                })
                counting = true
            }
        }
    }

    /** [source], once the store is [open]. */
    private fun <T> opening(source: () -> Flow<T>): Flow<T> = flow {
        open()
        emitAll(source())
    }

    /** After a write: what was read before it isn't the data any more. */
    private fun <R> changed(result: R): R = result.also { changeCount.incrementAndGet() }

    /**
     * The data as stored: the last reading, if nothing has changed since it began, or a new one. A screen that starts
     * four observations reads once, not four times. The lock is taken and let go on [io]: whoever holds it never waits
     * for the main thread, which may be the one waiting for it.
     */
    private suspend fun reading(): DataEditor = withContext(io) {
        open()
        readingLock.withLock {
            val count = changeCount.get()
            lastReading?.takeIf { it.first == count }?.second ?: read().also { lastReading = count to it }
        }
    }

    /**
     * Brings the database to the state the rules expect (a new one to the Personal space; what older versions left
     * fixed; what is too old in the trash forgotten), once, as the app starts, before anything reads it.
     */
    fun prepare() = db.runInTransaction { inEditor { startUp() } }

    /** [change] on a [DataEditor] of the database, inside the caller's transaction, with the links settled before it ends. */
    private fun <R> inEditor(change: DataEditor.() -> R): R {
        val persistence = RoomPersistence(db, clock)
        return DataEditor(persistence, clock).change().also { persistence.settleLinks() }
    }

    /** Applies [change] in one transaction, off the main thread; returns what it returns. */
    suspend fun <R> edit(change: DataEditor.() -> R): R {
        open()
        return changed(db.withTransaction { inEditor(change) })
    }

    /**
     * [change] with the DAO too, in one transaction: the sync with Pallino Cloud applies what the account has with the
     * app's rules, then writes its own bookkeeping (space_sync, meta) over what the change marked.
     */
    suspend fun <R> editWithSync(change: (DataEditor, DataDao) -> R): R {
        open()
        return changed(db.withTransaction { inEditor { change(this, db.data()) } })
    }

    /**
     * [block] on the DAO in one transaction, off the main thread, without the app's rules: for bookkeeping of the sync
     * that no rule of [DataEditor] reads or writes (the pictures on the account, blob_sync). Not for the user's data.
     */
    suspend fun <R> syncRows(block: (DataDao) -> R): R {
        open()
        return withContext(io) { db.runInTransaction<R> { block(db.data()) } }
    }

    /** [query] of the DAO, once the store is open: a Room flow of bookkeeping of the sync, as [syncRows] writes it. */
    fun <R> observeSyncRows(query: (DataDao) -> Flow<R>): Flow<R> = opening { query(db.data()) }

    /** Whether a space change hasn't reached the account yet; emits again after every change to the spaces. */
    fun observeSpacesToSync(): Flow<Boolean> = opening { db.data().observeSpacesToSync() }

    fun observeProjectsToSync(): Flow<Boolean> = opening { db.data().observeProjectsToSync() }

    /** Whether a note change hasn't reached the account yet; notes from before the sync have no row and count too. */
    fun observeNotesToSync(): Flow<Boolean> = opening { db.data().observeNotesToSync() }

    /** Whether a task change hasn't reached the account yet; tasks from before the sync have no row and count too. */
    fun observeTasksToSync(): Flow<Boolean> = opening { db.data().observeTasksToSync() }

    fun observeRefusedProjects(): Flow<List<RefusedProjectRow>> = opening { db.data().observeRefusedProjects() }

    fun observeMeta(key: String): Flow<String?> = opening { db.data().observeMeta(key) }

    /** What the sync knows of space [spaceId] on the account (its id there, its role and members); again after changes. */
    fun observeSpaceSync(spaceId: String): Flow<SpaceSyncEntity?> = opening { db.data().observeSpaceSync(spaceId) }

    suspend fun spaceSync(spaceId: String): SpaceSyncEntity? {
        open()
        return withContext(io) { db.data().spaceSync(spaceId) }
    }

    /**
     * What is kept in meta under [keys], read together and without the rules: nothing else is loaded, nothing written,
     * and the screens' shared reading stays as it is. What the sync asks before deciding whether there is anything to do.
     */
    suspend fun meta(vararg keys: String): Map<String, String?> {
        open()
        return withContext(io) { db.runInTransaction<Map<String, String?>> { keys.associateWith { db.data().meta(it) } } }
    }

    /**
     * The data as stored, read only: what it would save goes nowhere. The spaces, projects, places and preferences are
     * read here, in one transaction; the tasks, the notes and the trash when what is worked out from it needs them.
     */
    private fun read(): DataEditor = db.runInTransaction<DataEditor> { DataEditor(ReadOnly(RoomPersistence(db, clock)), clock) }

    /** The reading after every change, shared by every observer. */
    private val changes: Flow<DataEditor> = opening { db.invalidationTracker.createFlow(*TABLES) }
        .withIndex()
        // after the first, each is a change: counted here too, as the tracker's own count may come after
        .map { (i, _) -> if (i > 0) changeCount.incrementAndGet(); reading() }
        .flowOn(io)
        .shareIn(scope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    /**
     * [project] of the data as it is, again after every change that alters it. Each observer starts from a reading of
     * its own, so that what is read right after a change (a rename, then its name) already has it; then it follows
     * the shared readings, leaving out the one it finds there when it starts.
     */
    fun <R> observe(project: DataEditor.() -> R): Flow<R> = flow {
        emit(reading().project())
        emitAll(changes.drop(1).map { it.project() })
    }.flowOn(io).distinctUntilChanged()

    /**
     * [project] of the data as it is now, once, off the main thread: what an operation reads before it acts. Shares the
     * reading the observers have, while nothing has changed since.
     */
    suspend fun <R> get(project: DataEditor.() -> R): R = withContext(io) { reading().project() }

    // ---------------------------------------------------------------- one note, the notes without their text

    /**
     * Every note without its text, again after every change to the notes: no DataEditor and no text read, but for the
     * notes from before version 8 whose start isn't worked out yet ([deriveOldNotes]), worked out from their text here.
     */
    fun observeNoteHeaders(): Flow<List<NoteHeader>> = opening { db.invalidationTracker.createFlow("notes", "note_tags", "note_filter_tags") }
        .map { readHeaders() }
        .flowOn(io)
        .distinctUntilChanged()

    private fun readHeaders(): List<NoteHeader> = db.runInTransaction<List<NoteHeader>> {
        val dao = db.data()
        val rows = dao.noteHeaders()
        val tags = dao.noteTags().groupBy { it.noteId }
        val filterTags = dao.noteFilterTags().groupBy { it.noteId }
        val old = rows.filter { it.previewVersion != NOTE_DERIVED_VERSION }.map { it.id }
        val bodies = old.chunked(500).flatMap { dao.noteBodies(it) }.associate { it.noteId to it.body }
        val derived = old.chunked(500).flatMap { dao.notes(it) }
            .associate { e -> e.id to noteDerived(NoteRows(e, bodies[e.id].orEmpty(), tags[e.id].orEmpty()).toModel()) }
        rows.map { it.toHeader(tags[it.id].orEmpty(), filterTags[it.id].orEmpty(), derived[it.id]) }
    }

    /** The note [id], whole, again after every change to the notes; null while there is none. */
    fun observeNote(id: NoteId): Flow<Note?> = opening { db.invalidationTracker.createFlow("notes", "note_bodies", "note_tags") }
        .map { readNote(id) }
        .flowOn(io)
        .distinctUntilChanged()

    /** The rows of the note of [entity]: its text and its tags. */
    private fun rowsOf(dao: DataDao, entity: NoteEntity): NoteRows {
        val id = listOf(entity.id)
        return NoteRows(entity, dao.noteBodies(id).firstOrNull()?.body.orEmpty(), dao.noteTags(id))
    }

    suspend fun getNote(id: NoteId): Note? = withContext(io) {
        open()
        readNote(id)
    }

    private fun readNote(id: NoteId): Note? = db.runInTransaction<Note?> {
        val dao = db.data()
        dao.notes(listOf(id.value)).firstOrNull()?.let { rowsOf(dao, it).toModel() }
    }

    /** The templates, whole, again after every change to the notes. */
    fun observeTemplates(): Flow<List<Note>> = opening { db.invalidationTracker.createFlow("notes", "note_bodies", "note_tags") }
        .map {
            db.runInTransaction<List<Note>> {
                val dao = db.data()
                val rows = dao.templates()
                val ids = rows.map { it.id }
                val tags = ids.chunked(500).flatMap { dao.noteTags(it) }.groupBy { it.noteId }
                val bodies = ids.chunked(500).flatMap { dao.noteBodies(it) }.associate { it.noteId to it.body }
                rows.map { NoteRows(it, bodies[it.id].orEmpty(), tags[it.id].orEmpty()).toModel() }
            }
        }
        .flowOn(io)
        .distinctUntilChanged()

    /**
     * Saves a change to one note (its title, text, pin, tags, project) with the rules of [DataEditor.updateNote], reading
     * and writing that note only: one transaction, its row, its tags and what its text gives. Made to the note as it was
     * [from], the change is joined with what changed since ([joinedNote]). The note as saved; null when there is none.
     */
    suspend fun updateNote(note: Note, from: Note? = null): Note? {
        open()
        val result = db.withTransaction {
            val dao = db.data()
            val entity = dao.notes(listOf(note.id.value)).firstOrNull() ?: return@withTransaction null
            val before = rowsOf(dao, entity)
            val now = before.toModel()
            val saved = updatedNote(now, if (from == null) note else joinedNote(from, note, now)) { project -> dao.project(project.value)?.spaceId?.let(::SpaceId) }
            val rows = saved.toRows(entity.position)
            if (before.withoutDerived() == rows && entity.previewVersion == NOTE_DERIVED_VERSION) return@withTransaction saved
            val unchanged = before.withoutDerived() == rows
            val at = clock.instant().toString()
            val written = rows.withDerived(saved, if (unchanged) entity.updatedAt else at)
            NoteSyncMarks.mark(dao, listOf(before to written), at)
            dao.upsertNotes(listOf(written.note))
            if (written.body != before.body) dao.upsertNoteBodies(listOf(NoteBodyEntity(entity.id, written.body)))
            dao.deleteNoteTags(listOf(entity.id))
            dao.insertNoteTags(written.tags)
            dao.deleteNoteFilterTags(listOf(entity.id))
            dao.insertNoteFilterTags(written.filterTags.orEmpty())
            dao.deleteNoteAttachments(listOf(entity.id))
            dao.insertNoteAttachments(attachmentsOf(entity.id, written.body))
            saved
        }
        changed(Unit)
        return result
    }

    /**
     * Works out what the texts of the notes saved before version 8 (or with an older rule) give, a hundred at a time,
     * in the background; until then [observeNoteHeaders] works it out from their text.
     */
    suspend fun deriveOldNotes() = withContext(io) {
        open()
        while (RoomPersistence(db, clock).deriveOldNotes()) {
            changed(Unit)
            yield()
        }
    }

    // ---------------------------------------------------------------- the pictures of the notes

    suspend fun saveAttachment(row: AttachmentEntity) = withContext(io) {
        open()
        db.data().upsertAttachments(listOf(row))
    }

    suspend fun attachments(hashes: Collection<String>): List<AttachmentEntity> = withContext(io) {
        open()
        hashes.toList().chunked(500).flatMap { db.data().attachments(it) }
    }

    /**
     * The pictures no note shows and no trash entry would show again, kept since before [before] (ISO-8601): what can go.
     * The trash is read whole, its notes' texts too, so this runs in the background now and then.
     */
    suspend fun unusedAttachments(before: String): List<String> = withContext(io) {
        open()
        db.runInTransaction<List<String>> {
            val dao = db.data()
            val shown = dao.shownAttachments().toHashSet()
            val trashed = dao.trash().mapNotNull { TrashCodec.decode(it.data) }
                .flatMap { e -> e.notes.flatMap { imageFiles(it.body) } }.mapTo(HashSet(), ::imageHash)
            dao.attachments().filter { it.createdAt < before && it.hash !in shown && it.hash !in trashed }.map { it.hash }
        }
    }

    suspend fun forgetAttachments(hashes: List<String>) = withContext(io) {
        open()
        hashes.chunked(500).forEach { db.data().deleteAttachments(it) }
    }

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
            "spaces", "people", "projects", "places", "notes", "note_bodies", "note_tags", "tasks", "task_tags", "task_reminders",
            "trash", "settings",
        )
    }
}
