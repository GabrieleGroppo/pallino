package com.gabriele.pallino.data.local

import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.Persistence
import com.gabriele.pallino.data.Place
import com.gabriele.pallino.data.Project
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.TrashCodec
import com.gabriele.pallino.data.Trashed
import java.io.Closeable

/**
 * [com.gabriele.pallino.data.AppStore]'s lists in the Room database, while the screens still use the store: each save
 * is compared with what was last written, and only the rows that changed are written, in one transaction. Like the
 * SQLite it replaces, it works on the calling (main) thread. Repositories on Room will take its place.
 */
class RoomPersistence(private val db: PallinoDatabase) : Persistence, Closeable {
    private val dao = db.store()

    private var lastSpaces: Map<String, SpaceRows>? = null
    private var lastProjects: Map<String, ProjectEntity>? = null
    private var lastPlaces: Map<String, PlaceEntity>? = null
    private var lastNotes: Map<String, NoteRows>? = null
    private var lastTasks: Map<String, TaskRows>? = null
    private var lastTrash: Map<Long, TrashEntity>? = null

    /** Tables start empty; this tells "never saved" apart from "the user deleted everything". */
    private fun saved(what: String) = dao.meta("saved_$what") == "1"

    private fun markSaved(what: String) = dao.upsertMeta(MetaEntity("saved_$what", "1"))

    /** Runs [block] on [ids] a few hundred at a time (SQLite limits the parameters of a statement). */
    private fun <T> chunked(ids: Collection<T>, block: (List<T>) -> Unit) = ids.chunked(500).forEach(block)

    private fun spaceRows() = dao.people().groupBy { it.spaceId }.let { people ->
        dao.spaces().map { SpaceRows(it, people[it.id].orEmpty()) }
    }

    private fun noteRows() = dao.noteTags().groupBy { it.noteId }.let { tags ->
        dao.notes().map { NoteRows(it, tags[it.id].orEmpty()) }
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
        db.runInTransaction {
            val ids = rows.map { it.space.id }.toSet()
            chunked(before.keys - ids) { dao.deleteSpaces(it); dao.deletePeople(it) }
            val changed = rows.filter { before[it.space.id] != it }
            dao.upsertSpaces(changed.map { it.space })
            chunked(changed.map { it.space.id }) { dao.deletePeople(it) }
            dao.insertPeople(changed.flatMap { it.people })
            markSaved("spaces")
        }
        lastSpaces = rows.associateBy { it.space.id }
    }

    override fun loadProjects(): List<Project>? = if (!saved("projects")) null else dao.projects().also { rows ->
        lastProjects = rows.associateBy { it.id }
    }.map { it.toModel() }

    override fun saveProjects(projects: List<Project>) {
        val rows = projects.mapIndexed { i, p -> p.toEntity(i) }
        val before = lastProjects ?: dao.projects().associateBy { it.id }
        db.runInTransaction {
            chunked(before.keys - rows.map { it.id }.toSet()) { dao.deleteProjects(it) }
            dao.upsertProjects(rows.filter { before[it.id] != it })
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
        db.runInTransaction {
            chunked(before.keys - rows.map { it.id }.toSet()) { dao.deletePlaces(it) }
            dao.upsertPlaces(rows.filter { before[it.id] != it })
            markSaved("places")
        }
        lastPlaces = rows.associateBy { it.id }
    }

    override fun loadNotes(): List<Note>? = if (!saved("notes")) null else noteRows().also { rows ->
        lastNotes = rows.associateBy { it.note.id }
    }.map { it.toModel() }

    override fun saveNotes(notes: List<Note>) {
        val rows = notes.mapIndexed { i, n -> n.toRows(i) }
        val before = lastNotes ?: noteRows().associateBy { it.note.id }
        db.runInTransaction {
            chunked(before.keys - rows.map { it.note.id }.toSet()) { dao.deleteNotes(it); dao.deleteNoteTags(it) }
            val changed = rows.filter { before[it.note.id] != it }
            dao.upsertNotes(changed.map { it.note })
            chunked(changed.map { it.note.id }) { dao.deleteNoteTags(it) }
            dao.insertNoteTags(changed.flatMap { it.tags })
            markSaved("notes")
        }
        lastNotes = rows.associateBy { it.note.id }
    }

    override fun loadTasks(): List<Task>? = if (!saved("tasks")) null else taskRows().also { rows ->
        lastTasks = rows.associateBy { it.task.id }
    }.map { it.toModel() }

    override fun saveTasks(tasks: List<Task>) {
        val rows = tasks.mapIndexed { i, t -> t.toRows(i) }
        val before = lastTasks ?: taskRows().associateBy { it.task.id }
        db.runInTransaction {
            chunked(before.keys - rows.map { it.task.id }.toSet()) {
                dao.deleteTasks(it)
                dao.deleteTaskTags(it)
                dao.deleteReminders(it)
            }
            val changed = rows.filter { before[it.task.id] != it }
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
        db.runInTransaction {
            chunked(before.keys - rows.map { it.id }.toSet()) { dao.deleteTrash(it) }
            dao.upsertTrash(rows.filter { before[it.id] != it })
        }
        lastTrash = rows.associateBy { it.id }
    }

    override fun getSetting(key: String): String? = dao.setting(key)

    override fun setSetting(key: String, value: String) = dao.upsertSetting(SettingEntity(key, value))

    override fun allSettings(): Map<String, String> = dao.settings().associate { it.key to it.value }

    override fun clearSettings() = dao.clearSettings()

    /** Whether anything has been saved at all: the store started on this database before. */
    fun inUse(): Boolean = saved("spaces") || saved("tasks") || saved("notes")

    override fun close() = db.close()
}
