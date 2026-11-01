package com.gabriele.pallino.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Pallino's database since the move to Room. A new file: the old app's `pallino.db` is read once by
 * [com.gabriele.pallino.data.legacy.LegacyImporter] and kept. Never opened with a destructive fallback: each later
 * version comes with a migration, tested against the exported schemas (app/schemas).
 */
@Database(
    entities = [
        SpaceEntity::class, PersonEntity::class, ProjectEntity::class, PlaceEntity::class, NoteEntity::class,
        NoteTagEntity::class, TaskEntity::class, TaskTagEntity::class, ReminderEntity::class, TrashEntity::class,
        SettingEntity::class, MetaEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class PallinoDatabase : RoomDatabase() {
    abstract fun store(): StoreDao

    companion object {
        const val FILE = "pallino-room.db"

        /** The app's database. Main-thread queries are allowed while the store saves synchronously, as it did with SQLite. */
        fun open(context: Context): PallinoDatabase =
            Room.databaseBuilder(context.applicationContext, PallinoDatabase::class.java, FILE).allowMainThreadQueries().build()

        /** A database in memory, for tests. */
        fun inMemory(context: Context): PallinoDatabase =
            Room.inMemoryDatabaseBuilder(context.applicationContext, PallinoDatabase::class.java).allowMainThreadQueries().build()
    }
}
