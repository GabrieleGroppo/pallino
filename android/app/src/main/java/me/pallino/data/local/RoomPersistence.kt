package me.pallino.data.local

import me.pallino.data.Note
import me.pallino.data.Persistence
import me.pallino.data.Place
import me.pallino.data.Project
import me.pallino.data.Space
import me.pallino.data.Task
import me.pallino.data.TrashCodec
import me.pallino.data.Trashed
import me.pallino.logic.notes.NOTE_DERIVED_VERSION
import me.pallino.logic.notes.noteDerived
import java.io.Closeable
import java.time.Clock

/**
 * The data in the Room database, as [me.pallino.data.DataEditor] loads and saves it: each save is compared
 * with what was loaded or last written, and only the rows that changed are written. [RoomStore] uses it inside a
 * transaction; the legacy importer to write and read back what it moved. The tasks and the notes, which the editor
 * reads only when something needs them (maybe after the transaction of a reading), are each read in one of their own.
 */
class RoomPersistence(
    private val db: PallinoDatabase,
    /** When a space change happens, for the sync with Pallino Cloud (space_sync). */
    private val clock: Clock = Clock.systemUTC(),
) : Persistence, Closeable {
    private val dao = db.data()

    private var lastSpaces: Map<String, SpaceRows>? = null
    private var lastProjects: Map<String, ProjectEntity>? = null
    private var lastPlaces: Map<String, PlaceEntity>? = null
    private var lastNotes: Map<String, NoteRows>? = null
    private var lastTasks: Map<String, TaskRows>? = null
    private var lastTrash: Map<Long, TrashEntity>? = null

    /** Tables start empty; this tells "never saved" apart from "the user deleted everything". */
    private fun saved(what: String) = dao.meta("saved_$what") == "1"

    private fun markSaved(what: String) = dao.upsertMeta(MetaEntity("saved_$what", "1"))

    /** What a save writes: the keys of [before] that [rows] no longer have, and the [rows] that differ from [before]. */
    private inline fun <K, R> diff(before: Map<K, R>, rows: List<R>, key: (R) -> K): Pair<Set<K>, List<R>> {
        val keys = rows.mapTo(HashSet(), key)
        return before.keys.filterTo(LinkedHashSet()) { it !in keys } to rows.filter { before[key(it)] != it }
    }

    /** Runs [block] on [ids] a few hundred at a time (SQLite limits the parameters of a statement). */
    private fun <T> chunked(ids: Collection<T>, block: (List<T>) -> Unit) = ids.chunked(500).forEach(block)

    private fun spaceRows() = dao.people().groupBy { it.spaceId }.let { people ->
        dao.spaces().map { SpaceRows(it, people[it.id].orEmpty()) }
    }

    private fun noteRows(): List<NoteRows> {
        val tags = dao.noteTags().groupBy { it.noteId }
        val bodies = dao.noteBodies().associate { it.noteId to it.body }
        return dao.notes().map { NoteRows(it, bodies[it.id].orEmpty(), tags[it.id].orEmpty()) }
    }

    private fun taskRows(): List<TaskRows> {
        val tags = dao.taskTags().groupBy { it.taskId }
        val reminders = dao.reminders().groupBy { it.taskId }
        return dao.tasks().map { TaskRows(it, tags[it.id].orEmpty(), reminders[it.id].orEmpty()) }
    }

    override fun loadSpaces(): List<Space>? = if (!saved("spaces")) null else spaceRows().also { rows ->
        lastSpaces = rows.associateBy { it.space.id }
    }.map { it.toModel() }

    override fun saveSpaces(spaces: List<Space>) {
        val rows = spaces.mapIndexed { i, s -> s.toRows(i) }
        val before = lastSpaces ?: spaceRows().associateBy { it.space.id }
        val (gone, changed) = diff(before, rows) { it.space.id }
        db.runInTransaction {
            chunked(gone) { dao.deleteSpaces(it); dao.deletePeople(it) }
            dao.upsertSpaces(changed.map { it.space })
            chunked(changed.map { it.space.id }) { dao.deletePeople(it) }
            dao.insertPeople(changed.flatMap { it.people })
            markChanged(before, rows)
            markSaved("spaces")
        }
        lastSpaces = rows.associateBy { it.space.id }
    }

    /**
     * Notes in space_sync what the account doesn't have yet: a new space, a new name, colour or prompt, a space deleted
     * (one the account never had is simply forgotten), one back from the trash. Order and people aren't synced.
     */
    private fun markChanged(before: Map<String, SpaceRows>, rows: List<SpaceRows>) {
        val now = clock.instant().toString()
        val sync = dao.spaceSync().associateBy { it.spaceId }
        val ids = rows.map { it.space.id }.toSet()
        val gone = (before.keys - ids).mapNotNull(sync::get)
        chunked(gone.filter { it.remoteId == null }.map { it.spaceId }) { dao.deleteSpaceSync(it) }
        val marked = gone.filter { it.remoteId != null && it.deletedAt == null }.map { it.copy(deletedAt = now, pending = true) } +
            rows.mapNotNull { row ->
                val old = before[row.space.id]?.space
                val r = sync[row.space.id]
                val changed = old == null || old.name != row.space.name || old.palette != row.space.palette || old.prompt != row.space.prompt
                when {
                    !changed && r?.deletedAt == null -> null
                    r == null -> SpaceSyncEntity(row.space.id, null, now, null, pending = true)
                    else -> r.copy(updatedAt = now, deletedAt = null, pending = true)
                }
            }
        dao.upsertSpaceSync(marked)
    }

    override fun loadProjects(): List<Project>? = if (!saved("projects")) null else dao.projects().also { rows ->
        lastProjects = rows.associateBy { it.id }
    }.map { it.toModel() }

    override fun saveProjects(projects: List<Project>) {
        val rows = projects.mapIndexed { i, p -> p.toEntity(i) }
        val before = lastProjects ?: dao.projects().associateBy { it.id }
        val (gone, changed) = diff(before, rows) { it.id }
        db.runInTransaction {
            chunked(gone) { dao.deleteProjects(it) }
            dao.upsertProjects(changed)
            val now = clock.instant().toString()
            val sync = dao.projectSync().associateBy { it.projectId }
            val syncIcons = dao.meta(SYNC_PROJECT_ICONS) == "1"
            val goneSync = gone.mapNotNull(sync::get)
            chunked(goneSync.filter { it.remoteId == null }.map { it.projectId }) { dao.deleteProjectSync(it) }
            val marked = goneSync.filter { it.remoteId != null && it.deletedAt == null }.map { it.copy(deletedAt = now, pending = true, error = null) } +
                rows.mapNotNull { row ->
                    val old = before[row.id]
                    val state = sync[row.id]
                    if (old != null && old.name == row.name && old.spaceId == row.spaceId &&
                        (!syncIcons || old.icon == row.icon) && state?.deletedAt == null) null
                    // changed: what the account refused may be right now
                    else state?.copy(updatedAt = now, deletedAt = null, pending = true, error = null) ?: ProjectSyncEntity(row.id, null, now, null)
                }
            dao.upsertProjectSync(marked)
            markSaved("projects")
        }
        lastProjects = rows.associateBy { it.id }
    }

    override fun loadPlaces(): List<Place>? = if (!saved("places")) null else dao.places().also { rows ->
        lastPlaces = rows.associateBy { it.id }
    }.map { it.toModel() }

    override fun savePlaces(places: List<Place>) {
        val rows = places.mapIndexed { i, p -> p.toEntity(i) }
        val before = lastPlaces ?: dao.places().associateBy { it.id }
        val (gone, changed) = diff(before, rows) { it.id }
        db.runInTransaction {
            chunked(gone) { dao.deletePlaces(it) }
            dao.upsertPlaces(changed)
            markSaved("places")
        }
        lastPlaces = rows.associateBy { it.id }
    }

    override fun loadNotes(): List<Note>? = db.runInTransaction<List<Note>?> {
        if (!saved("notes")) null else noteRows().also { rows -> lastNotes = rows.associateBy { it.note.id } }.map { it.toModel() }
    }

    /**
     * Writes the notes that changed, whatever wrote them (the editor, an import, a restore, the trash, the legacy
     * importer), with what their text gives worked out again ([noteDerived]) when what it is made from changed, or
     * with an older rule; a note that only moved keeps them, and its [NoteEntity.updatedAt]. The order is kept with
     * [orderKeys]: a note added or moved is the only row written for it.
     */
    override fun saveNotes(notes: List<Note>) {
        val before = lastNotes ?: noteRows().associateBy { it.note.id }
        val keys = orderKeys(notes.map { it.id.value }) { before[it]?.note?.position }
        val rows = notes.mapIndexed { i, n -> n.toRows(keys[i]) }
        val now = clock.instant().toString()
        val saved = rows.mapIndexed { i, row ->
            val old = before[row.note.id]
            // the same but for its place in the list (and what is worked out from it)
            val onlyMoved = old != null && old.withoutDerived().movedTo(row.note.position) == row
            when {
                onlyMoved && old!!.note.previewVersion == NOTE_DERIVED_VERSION ->
                    if (old.note.position == row.note.position) old else old.copy(note = old.note.copy(position = row.note.position), filterTags = null)
                else -> row.withDerived(notes[i], if (onlyMoved) old!!.note.updatedAt else now)
            }
        }
        val (gone, changed) = diff(before, saved) { it.note.id }
        db.runInTransaction {
            // what goes to Pallino Cloud: the notes made, changed (not only moved) and deleted
            NoteSyncMarks.mark(dao, gone.map { before[it] to null } + changed.map { before[it.note.id] to it }, now)
            chunked(gone) {
                dao.deleteNotes(it)
                dao.deleteNoteBodies(it)
                dao.deleteNoteTags(it)
                dao.deleteNoteFilterTags(it)
                dao.deleteNoteAttachments(it)
            }
            dao.upsertNotes(changed.map { it.note })
            // a text is written only when it changed: pinning or moving a long note doesn't write it
            dao.upsertNoteBodies(changed.filter { before[it.note.id]?.body != it.body }.map { NoteBodyEntity(it.note.id, it.body) })
            chunked(changed.map { it.note.id }) { dao.deleteNoteTags(it) }
            dao.insertNoteTags(changed.flatMap { it.tags })
            // the tags a note writes change only with what it is made from, and then it has them anew
            val derived = changed.filter { it.filterTags != null }
            chunked(derived.map { it.note.id }) {
                dao.deleteNoteFilterTags(it)
                dao.deleteNoteAttachments(it)
            }
            dao.insertNoteFilterTags(derived.flatMap { it.filterTags.orEmpty() })
            // and so do the pictures it shows
            dao.insertNoteAttachments(derived.flatMap { attachmentsOf(it.note.id, it.body) })
            markSaved("notes")
        }
        lastNotes = saved.associateBy { it.note.id }
    }

    /**
     * Works out again, a [limit] at a time, what the text of notes saved before version 8 (or with an older rule)
     * gives; true while some are left. Their [NoteEntity.updatedAt] stays as it is.
     */
    fun deriveOldNotes(limit: Int = 100): Boolean = db.runInTransaction<Boolean> {
        val ids = dao.notesToDerive(NOTE_DERIVED_VERSION, limit)
        if (ids.isEmpty()) return@runInTransaction false
        val tags = dao.noteTags(ids).groupBy { it.noteId }
        val bodies = dao.noteBodies(ids).associate { it.noteId to it.body }
        dao.notes(ids).forEach { entity ->
            val d = noteDerived(NoteRows(entity, bodies[entity.id].orEmpty(), tags[entity.id].orEmpty()).toModel())
            dao.updateNoteDerived(entity.id, d.preview, NOTE_DERIVED_VERSION, d.todoTotal, d.todoDone, d.titleLine)
            dao.deleteNoteFilterTags(listOf(entity.id))
            dao.insertNoteFilterTags(d.filterTags.mapIndexed { i, t -> NoteFilterTagEntity(entity.id, i, t) })
            dao.deleteNoteAttachments(listOf(entity.id))
            dao.insertNoteAttachments(attachmentsOf(entity.id, bodies[entity.id].orEmpty()))
        }
        ids.size == limit
    }

    override fun loadTasks(): List<Task>? = db.runInTransaction<List<Task>?> {
        if (!saved("tasks")) null else taskRows().also { rows -> lastTasks = rows.associateBy { it.task.id } }.map { it.toModel() }
    }

    /**
     * Writes the tasks that changed; the order is kept with [orderKeys], so a task added or moved is one row. A task that
     * changed (not only moved) gets [TaskEntity.updatedAt] now, and its mark for Pallino Cloud ([TaskSyncMarks]).
     */
    override fun saveTasks(tasks: List<Task>) {
        val before = lastTasks ?: taskRows().associateBy { it.task.id }
        val keys = orderKeys(tasks.map { it.id.value }) { before[it]?.task?.position }
        val now = clock.instant().toString()
        val rows = tasks.mapIndexed { i, t ->
            val row = t.toRows(keys[i])
            val old = before[row.task.id]
            when {
                old == null -> row.stamped(now)
                // the same but for its place in the list: it keeps when it last changed
                old.withoutStamp().movedTo(row.task.position) == row -> if (old.task.position == row.task.position) old else old.movedTo(row.task.position)
                else -> row.stamped(now)
            }
        }
        val (gone, changed) = diff(before, rows) { it.task.id }
        db.runInTransaction {
            TaskSyncMarks.mark(dao, gone.map { before[it] to null } + changed.map { before[it.task.id] to it }, now)
            chunked(gone) {
                dao.deleteTasks(it)
                dao.deleteTaskTags(it)
                dao.deleteReminders(it)
            }
            dao.upsertTasks(changed.map { it.task })
            chunked(changed.map { it.task.id }) {
                dao.deleteTaskTags(it)
                dao.deleteReminders(it)
            }
            dao.insertTaskTags(changed.flatMap { it.tags })
            dao.insertReminders(changed.flatMap { it.reminders })
            markSaved("tasks")
        }
        lastTasks = rows.associateBy { it.task.id }
    }

    override fun loadTrash(): List<Trashed> = dao.trash().also { rows ->
        lastTrash = rows.associateBy { it.id }
    }.mapNotNull { TrashCodec.decode(it.data) }

    override fun saveTrash(trash: List<Trashed>) {
        val rows = trash.map { TrashEntity(it.id, it.at.toString(), it.label, TrashCodec.encode(it)) }
        val before = lastTrash ?: dao.trash().associateBy { it.id }
        val (gone, changed) = diff(before, rows) { it.id }
        db.runInTransaction {
            chunked(gone) { dao.deleteTrash(it) }
            dao.upsertTrash(changed)
        }
        lastTrash = rows.associateBy { it.id }
    }

    override fun getSetting(key: String): String? = dao.setting(key)

    override fun setSetting(key: String, value: String) = dao.upsertSetting(SettingEntity(key, value))

    override fun allSettings(): Map<String, String> = dao.settings().associate { it.key to it.value }

    override fun clearSettings() = dao.clearSettings()

    /**
     * Empties a task's link to a note or a parent task that isn't there, as the foreign keys do when one goes: run
     * before a transaction that saved notes or tasks ends, it keeps an old backup's broken link from failing it.
     */
    fun settleLinks() {
        dao.dropLinksToGoneNotes()
        dao.dropLinksToGoneParents()
    }

    /** Whether anything has been saved at all: the store started on this database before. */
    fun inUse(): Boolean = saved("spaces") || saved("tasks") || saved("notes")

    override fun close() = db.close()
}
