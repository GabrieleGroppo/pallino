package com.gabriele.pallino.data.legacy

import android.content.Context
import com.gabriele.pallino.data.Backup
import com.gabriele.pallino.data.local.MetaEntity
import com.gabriele.pallino.data.local.PallinoDatabase
import com.gabriele.pallino.data.local.RoomPersistence
import java.io.File

/**
 * Moves the old app's database into Room, once, when the app first starts on Room:
 *
 * 1. only when Room has never been used and `pallino.db` is there (the marker, not an empty database, says it was done);
 * 2. a copy of the file (with its journal) is read, so the original is never written to; an older copy is upgraded;
 * 3. everything gets ids ([LegacyMapper]) and is written in one transaction, then read back and compared: any
 *    difference undoes it all, and the app tries again at the next start rather than starting empty;
 * 4. the old file is then renamed and kept ([KEPT]) until the user says it can go.
 */
class LegacyImporter(private val context: Context, private val db: PallinoDatabase) {

    /** What was moved, for the marker and for tests. */
    data class Summary(val spaces: Int, val tasks: Int, val notes: Int, val projects: Int, val places: Int, val trash: Int, val settings: Int) {
        override fun toString() = "spaces=$spaces tasks=$tasks notes=$notes projects=$projects places=$places trash=$trash settings=$settings"
    }

    /** Imports the old database if it is due; null when there was nothing to do. Throws if it couldn't be moved. */
    fun importIfNeeded(): Summary? {
        val dao = db.data()
        val legacy = context.getDatabasePath(LegacyDatabase.FILE)
        if (dao.meta(MARKER) != null || RoomPersistence(db).inUse() || !legacy.exists()) return null
        val work = File(context.noBackupFilesDir, "legacy-import").apply { deleteRecursively(); mkdirs() }
        try {
            val copy = File(work, LegacyDatabase.FILE)
            SIDE_FILES.forEach { suffix -> File(legacy.path + suffix).takeIf { it.exists() }?.copyTo(File(copy.path + suffix)) }
            val contents = LegacyDatabase(context, copy.path).use { it.read() }
            val summary = write(LegacyMapper.map(contents))
            SIDE_FILES.forEach { suffix -> File(legacy.path + suffix).takeIf { it.exists() }?.renameTo(context.getDatabasePath(KEPT + suffix)) }
            return summary
        } finally {
            work.deleteRecursively()
        }
    }

    /**
     * Writes [data] into Room, reads it back and compares, and leaves the marker: all or nothing. A task's link to a note
     * or a parent task the old database no longer had is emptied first, as the foreign keys of Room want.
     */
    fun write(contents: Backup.Contents): Summary {
        val noteIds = contents.notes.map { it.id }.toSet()
        val taskIds = contents.tasks.map { it.id }.toSet()
        val data = Backup.Contents(
            contents.tasks.map { t -> t.copy(noteId = t.noteId?.takeIf { it in noteIds }, parentId = t.parentId?.takeIf { it in taskIds }) },
            contents.notes, contents.settings, contents.exportedAt, contents.spaces, contents.projects, contents.places, contents.trash,
        )
        val persistence = RoomPersistence(db)
        val summary = Summary(
            data.spaces.size, data.tasks.size, data.notes.size, data.projects.size, data.places.size, data.trash.size,
            data.settings.orEmpty().size,
        )
        db.runInTransaction {
            persistence.saveSpaces(data.spaces)
            persistence.saveProjects(data.projects)
            persistence.savePlaces(data.places)
            persistence.saveNotes(data.notes)
            persistence.saveTasks(data.tasks)
            persistence.saveTrash(data.trash)
            data.settings.orEmpty().forEach { (key, value) -> persistence.setSetting(key, value) }
            val readBack = RoomPersistence(db)
            check(readBack.loadSpaces() == data.spaces) { "Spaces differ after the import" }
            check(readBack.loadProjects() == data.projects) { "Projects differ after the import" }
            check(readBack.loadPlaces() == data.places) { "Places differ after the import" }
            check(readBack.loadNotes() == data.notes) { "Notes differ after the import" }
            check(readBack.loadTasks() == data.tasks) { "Tasks differ after the import" }
            check(readBack.loadTrash() == data.trash) { "The trash differs after the import" }
            check(readBack.allSettings() == data.settings.orEmpty()) { "Settings differ after the import" }
            db.data().upsertMeta(MetaEntity(MARKER, summary.toString()))
        }
        return summary
    }

    companion object {
        /** In the meta table once the old database has been moved. */
        const val MARKER = "legacy_import"

        /** What the old database is renamed to once it has been moved. */
        const val KEPT = "pallino-legacy.db"

        private val SIDE_FILES = listOf("", "-journal", "-wal", "-shm")
    }
}
