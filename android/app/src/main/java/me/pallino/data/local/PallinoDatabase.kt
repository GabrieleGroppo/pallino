package me.pallino.data.local

import me.pallino.logic.projects.ProjectIconKeys
import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.AutoMigrationSpec
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Pallino's database since the move to Room. A new file: the old app's `pallino.db` is read once by
 * [me.pallino.data.legacy.LegacyImporter] and kept. Never opened with a destructive fallback: each later
 * version comes with a migration, tested against the exported schemas (android/app/schemas).
 */
@Database(
    entities = [
        SpaceEntity::class, PersonEntity::class, ProjectEntity::class, PlaceEntity::class, NoteEntity::class,
        NoteTagEntity::class, TaskEntity::class, TaskTagEntity::class, ReminderEntity::class, TrashEntity::class,
        SettingEntity::class, MetaEntity::class, SpaceSyncEntity::class, ProjectSyncEntity::class, NoteFilterTagEntity::class, NoteSyncEntity::class,
        NoteBodyEntity::class, AttachmentEntity::class, NoteAttachmentEntity::class, TaskSyncEntity::class, BlobSyncEntity::class,
    ],
    // 2: the words of its note a task was extracted from (tasks.source); 3: a task started by hand (tasks.started);
    // 4: how long a task takes (tasks.duration_minutes); 5: the spaces on the Pallino Cloud account (space_sync);
    // 6: the projects on the account (project_sync); 7: when a note was made (notes.created_at); 8: what a note's text
    // gives, for the lists (notes.preview, the to-dos, title_line, updated_at, note_filter_tags); 9: notes.position and
    // tasks.position are sparse order keys (the same columns, spread out: SpreadOrderKeys); 10: the texts of the notes
    // in note_bodies, and foreign keys (MIGRATION_9_10, by hand: Room's own would lose the texts); 11: the pictures of
    // the notes (attachments, note_attachments); 12: spaces shared between accounts (space_sync.role, membership_id,
    // owner, members) and the projects the account refused (project_sync.error); 13: the notes on the account (note_sync);
    // 14: the tasks on the account (task_sync) and when a task last changed (tasks.updated_at); 15: the pictures of the
    // notes in the spaces on the account (blob_sync); 16: the icon of a project (projects.icon); 17: the notes of the
    // types that went, lists and bookmarks, are notes (notes.type, the same column: NotesOfOldTypes); 18: the text a
    // note's was changed from, while it waits to go to the account (note_sync.text_base)
    version = 18,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5), AutoMigration(from = 5, to = 6), AutoMigration(from = 6, to = 7),
        AutoMigration(from = 7, to = 8), AutoMigration(from = 8, to = 9, spec = PallinoDatabase.SpreadOrderKeys::class),
        AutoMigration(from = 10, to = 11), AutoMigration(from = 11, to = 12), AutoMigration(from = 12, to = 13),
        AutoMigration(from = 13, to = 14), AutoMigration(from = 14, to = 15),
        AutoMigration(from = 15, to = 16, spec = PallinoDatabase.SuggestProjectIcons::class),
        AutoMigration(from = 16, to = 17, spec = PallinoDatabase.NotesOfOldTypes::class), AutoMigration(from = 17, to = 18),
    ],
)
abstract class PallinoDatabase : RoomDatabase() {
    abstract fun data(): DataDao

    /** 8 → 9: the indices of notes and tasks become order keys [ORDER_STEP] apart, in the same order. */
    class SpreadOrderKeys : AutoMigrationSpec {
        override fun onPostMigrate(db: SupportSQLiteDatabase) {
            db.execSQL("UPDATE notes SET position = position * $ORDER_STEP")
            db.execSQL("UPDATE tasks SET position = position * $ORDER_STEP")
        }
    }

    /** 15 → 16: the projects there are get the icon their name suggests, as a new one does; none for the others. */
    class SuggestProjectIcons : AutoMigrationSpec {
        override fun onPostMigrate(db: SupportSQLiteDatabase) {
            val icons = db.query("SELECT id, name FROM projects").use { c ->
                buildList { while (c.moveToNext()) ProjectIconKeys.suggest(c.getString(1))?.let { add(c.getString(0) to it) } }
            }
            icons.forEach { (id, icon) -> db.execSQL("UPDATE projects SET icon = ? WHERE id = ?", arrayOf<Any>(icon, id)) }
        }
    }

    /**
     * 16 → 17: a list or a bookmark, types that went, is a note, its title and text as they were. Done here once, not
     * as each is saved again, so that no note looks changed: the sync sends nothing and the date it changed stays.
     */
    class NotesOfOldTypes : AutoMigrationSpec {
        override fun onPostMigrate(db: SupportSQLiteDatabase) {
            db.execSQL("UPDATE notes SET type = 'note' WHERE type NOT IN ('note', 'template')")
        }
    }

    companion object {
        const val FILE = "pallino-room.db"

        /**
         * The app's database, used off the main thread: the app opens it on I/O as it starts. [mainThreadQueries] is for
         * tests that set data up on the test's thread.
         */
        fun open(context: Context, mainThreadQueries: Boolean = false): PallinoDatabase =
            Room.databaseBuilder(context.applicationContext, PallinoDatabase::class.java, FILE)
                .addMigrations(MIGRATION_9_10)
                .apply { if (mainThreadQueries) allowMainThreadQueries() }
                .build()

        /** A database in memory, for tests: queries and transactions run at once, on the calling thread. */
        fun inMemory(context: Context): PallinoDatabase =
            Room.inMemoryDatabaseBuilder(context.applicationContext, PallinoDatabase::class.java).allowMainThreadQueries()
                .setQueryExecutor { it.run() }.setTransactionExecutor { it.run() }.build()
    }
}
