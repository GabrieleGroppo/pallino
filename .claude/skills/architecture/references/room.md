# Room (phase 9)

There is no Room in the build yet. Don't add Room dependencies, entities or DAOs before phase 9 of `docs/MVVM.md`;
until then persistence goes through the `AppStore` adapters. This file fixes the conventions for when it arrives.

## Build

- KSP and the Room Gradle plugin, in versions that work with AGP 9's built-in Kotlin (no `kotlin-android`
  plugin here; Kotlin is pinned through the root buildscript classpath). Check compatibility when adding them;
  every version goes in `gradle/libs.versions.toml`.
- `room { schemaDirectory("$projectDir/schemas") }`, with the schemas committed; `room-testing` for migration tests.

## The database

- A new file name (not `pallino.db`, which stays the legacy database), `version = 1`, `exportSchema = true`.
- Never `fallbackToDestructiveMigration*`. From version 2, each schema change has a migration (explicit or
  `AutoMigration`) tested with `MigrationTestHelper` from the exported schemas.
- Built once in the container (`PallinoApp`) and passed to the Room repositories.
- Decide the Android backup rules with it (`android:allowBackup`, data extraction rules): which files are
  copied, and what a restore that brings back the legacy `pallino.db` does (the importer below picks it up).

## Entities

`data/<domain>/local/<Name>Entity.kt`; tables and columns in `snake_case`:

```kotlin
@Entity(
    tableName = "tasks",
    foreignKeys = [
        ForeignKey(SpaceEntity::class, ["id"], ["space_id"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(NoteEntity::class, ["id"], ["note_id"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("space_id"), Index("note_id"), Index("parent_id"), Index("project_id")],
)
data class TaskEntity(
    @PrimaryKey val id: String,                          // UUID
    @ColumnInfo(name = "space_id") val spaceId: String,
    val position: Int,                                   // display order, not identity
    val title: String,
    @ColumnInfo(name = "due_day") val dueDay: Long?,     // epoch day
    // …
)
```

- Ids are UUID strings; the order a list is shown in is a `position` column.
- `onDelete` follows the app's rules: a cascade only where the rule is unconditional. Deleting a note keeps its
  tasks and records the relink for the trash (`AppStore.deleteNote`), so `note_id` is `SET_NULL` and the repository
  writes the trash entry in the same transaction; a space is deleted or moved by `SpaceRepository`, so `RESTRICT`.
- Index every foreign key column and the columns screens filter on.
- Dates absolute: `LocalDate` as epoch day (`Long`), times and date-times in one encoding per kind, through
  type converters. No column is updated just because the day changed.
- Data that is searched or linked (tags, people, reminders) gets its own table or an association table; values
  treated as a whole stay encoded in a column with the existing codecs (`RecurrenceCodec`, `HabitCodec` in
  `data/Recurrence.kt`).
- Decide the trash before the first schema: rows with a `deleted_at` column (the tombstones a future sync needs
  too) or snapshots as today (`TrashCodec` in `data/Trash.kt`). Write the choice in `docs/MVVM.md`.

## DAOs, mappers, repositories

- `data/<domain>/local/<Name>Dao.kt`: `@Query` returning `Flow<…>` for what is observed, `suspend` for one-shot
  reads and writes, `@Transaction` on reads with `@Relation`. DAOs are used only by the Room repositories.
- `data/<domain>/local/<Name>Mappers.kt`: `TaskEntity.toModel()` and `Task.toEntity(position)`; the only place
  entities and models meet.
- `Room<Domain>Repository` implements the same interface as the adapter it replaces and runs the same contract
  tests (see `repository.md`). Writes touching several tables use Room's transaction API (`withTransaction` in
  Room 2).

## Importing the legacy database once

`data/legacy/LegacyDatabaseImporter`, run at start-up before any screen reads data:

1. The condition is "no import marker in the Room database and `pallino.db` exists", not "Room is empty".
2. Copy `pallino.db` with its `-wal`, `-shm` or `-journal` files (recent writes may be in the WAL); the original
   is never opened for writing.
3. Read the copy through `AppStore(SqlitePersistence(copy))`, so the legacy rules apply as they do today (unique
   space names, flattened subtasks, merged same-name projects, people from tasks, purged trash; older database
   versions upgrade the copy). This needs `SqlitePersistence` to take a file name and `AppStore` no longer to
   write the `Spaces` global (phase 7). Read tasks with a fixed `today`, since the store turns epoch days into
   offsets from it.
4. Map to the transfer model shared with backup import: Int task ids and space indices become UUIDs; parent,
   note, project and person links, trash entries (`spaceNames`, relinks) and the preferences naming a space
   (`space`, `tasksSpace`, `notesSpace`, `spaceOpening`) follow them.
5. Write everything in one transaction, then verify against the source: counts per kind, every link resolves,
   order, dates and reminders equal. Write the marker with the source counts, then set the alarms again.
6. On failure nothing is written; the app doesn't start on an empty database as if it were new: it says so and
   tries again at the next start.
7. After success rename the legacy files (`pallino-legacy.db`…) and keep them; delete them only when the user
   confirms.

Tests (Robolectric, in-memory Room): a fixture written by `SqlitePersistence` with every feature (subtasks, note
links, projects, people, places, reminders, recurrence, habits, archived notes, templates, trash entries,
preferences naming spaces) imported and compared field by field after mapping; a failure in the middle leaves
Room empty and the legacy file untouched; a second run does nothing; a fixture from an older database version
imports through the copy's upgrade.
