# Room

The database is the only copy of the data. `docs/MVVM.md` ("Avanzamento delle fasi 8–9") explains the choices.

## The database

- `data/local/PallinoDatabase`, file `pallino-room.db` (`pallino.db` stays the legacy database), schemas exported to
  `app/schemas` and committed. Never `fallbackToDestructiveMigration*`: from version 2, each schema change has a
  migration tested with `MigrationTestHelper` from the exported schemas.
- Made once in `PallinoApp`, which runs the legacy importer and `RoomStore.prepare()` before anything reads data.
- `allowMainThreadQueries()` only for that start-up step; repositories never query on the main thread.
- Tests: `PallinoDatabase.inMemory` (queries and transactions on the calling thread) through `TestData`.

## Tables and entities

`data/local/Entities.kt`; tables and columns in `snake_case`. Ids are UUID strings; the order a list is shown in is a
`position` column. Dates are epoch days, moments ISO-8601 text. Tags, people and reminders have rows of their own;
values handled as a whole stay encoded in one column (`RecurrenceCodec`, `HabitCodec`). The trash keeps snapshots
(`TrashCodec`). No foreign keys yet: relations are kept by `DataEditor` inside one transaction (deleting a note
records the relinks for the trash, deleting a space moves or trashes what is in it). Adding them is a version-2
migration that rebuilds the tables.

## Reading and writing

- `RoomStore.edit { }`: one transaction; `DataEditor` loaded through `RoomPersistence`, which writes only the rows
  that changed (`DataDao`). A load reads the spaces, projects, places and preferences; the tasks, the notes and the
  trash the first time the operation uses them. It takes the data as saved: what older versions left is fixed once,
  as the app starts (`RoomStore.prepare` → `DataEditor.startUp`), and by the operations that bring data in.
- `RoomStore.observe { }`: Room's invalidation tracker, one shared reading per change, a fresh reading per new
  observer; the projection runs on the I/O dispatcher. `RoomStore.get { }` is the same once, for a repository's
  `suspend fun getX()`: not `observeX().first()`.
- What a list or one note needs reads its own rows, without `DataEditor`: `RoomStore.observeNoteHeaders` (no text),
  `observeNote`, `getNote`, `updateNote` (one note, with the shared rules of `data/NoteRules.kt`).
- Entities and models meet only in `data/local/Mappers.kt`. DAOs are used only by the Room side of the data layer
  (`RoomPersistence`, `RoomStore`, the sync stores through `editWithSync`) and by the importer.

## Importing the legacy database once

`data/legacy/LegacyImporter`, at start-up: when there is no import marker and `pallino.db` exists, it copies the file
with its `-wal`/`-shm`/`-journal`, reads the copy (`LegacyDatabase`, old versions upgraded on the copy), maps Int ids
and space positions to UUIDs (`LegacyMapper`, preferences and trash included), writes everything in one transaction,
reads it back and compares, writes the marker, and renames the original to `pallino-legacy.db`, kept until the user
confirms. Test it with fixtures of every legacy version, field by field.
