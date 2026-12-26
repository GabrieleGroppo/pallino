# Repositories, adapters and use cases

Every domain has its interface in `data/<domain>` and one implementation on Room in `data/<domain>/local`, made
once in `AppContainer`. ViewModel tests use the in-memory fakes in `android/app/src/test/.../data/Fakes.kt`. What isn't the
user's data can sit in a file instead (`FileCaptureDraftRepository`, Add's draft), behind the same kind of interface.

## The interface

`data/<domain>/<Domain>Repository.kt`, next to the domain's models and id:

```kotlin
@JvmInline value class NoteId(val value: String)

/** The notes of every space. Writes are main-safe; observers see a change after the write returns. */
interface NoteRepository {
    /** Notes of [space] (every space when null) in display order, templates and archived ones included. */
    fun observeNotes(space: SpaceId? = null): Flow<List<Note>>
    /** null while there is no such note (never written, or deleted). */
    fun observeNote(id: NoteId): Flow<Note?>
    suspend fun create(note: Note): Note
    suspend fun update(note: Note)
    suspend fun archive(id: NoteId, archived: Boolean = true)
    /** Moves the note to the trash; the entry puts it back with its links. null if there was no such note. */
    suspend fun delete(id: NoteId): TrashId?
    /** A new note from template [id], or null if it isn't a template. */
    suspend fun useTemplate(id: NoteId): Note?
}
```

- Say in KDoc what a caller can't guess: order, what is included, what happens with a missing id, when observers
  see the change.
- `observe…` returns a cold `Flow` that emits the current value first; no `StateFlow` or `current()` in the
  interface (the ViewModel makes its own `StateFlow`).
- Operations are what the user does; when an operation has rules (`complete` a recurring task, `useTemplate`),
  it is a method, not an `update` the caller fills in.
- Expected outcomes the UI must tell apart are a sealed result:

```kotlin
sealed interface RenameSpaceResult {
    data object Renamed : RenameSpaceResult
    data object NameTaken : RenameSpaceResult
}
```

- Unexpected failures (storage, I/O) don't leak backend types: the implementation wraps `SQLiteException`,
  `IOException` and the like in the data layer's own exception type (introduced in phase 1), which ViewModels
  catch.

## The Room implementation

`data/<domain>/local/Room<Domain>Repository.kt`, over `data/local/RoomStore`:

```kotlin
class RoomNoteRepository(private val data: RoomStore) : NoteRepository {
    override fun observeNotes(): Flow<List<Note>> = data.observe { notes.toList() }
    override suspend fun archive(id: NoteId, archived: Boolean) = data.edit { archiveNote(id, archived) }
}
```

- `edit { }` runs one transaction off the main thread: the data is loaded into a `DataEditor` (the app's rules), the
  operation applied, and only the rows that changed are written. Return what the caller needs (an id, a trash entry).
- `observe { }` reads from the database again after every change to its tables; each observer starts from a fresh
  reading, so a read right after a write sees it. Project only what the domain needs: the flow is distinct.
- New rules go in `DataEditor` (or in `logic`, if they don't need the data), never in the repository or a ViewModel.
- Nothing is cached between changes: the database is the only copy.

## Operations across domains

Deleting or moving a space, restoring from the trash and importing touch several domains. Each is one method on
the domain that owns it (`SpaceRepository.delete(id, moveTo)`), atomic in the data layer: one `RoomStore.edit { }`
(`deleteSpace`), so one transaction. A ViewModel or use case never
performs several writes in a row to keep relations consistent.

## Use cases

`logic/<domain>/<Verb><Noun>.kt`, when logic combines several repositories or is shared by several ViewModels:

```kotlin
class ObserveOthersTasks(
    private val spaces: SpaceRepository,
    private val sharing: SharingRepository?,
    private val settings: SettingsRepository,
) {
    operator fun invoke(): Flow<OthersTasks> =
        combine(memberOf(), settings.observeSettings().map { it.othersTasks }.distinctUntilChanged(), ::OthersTasks)

    // the spaces shared with them, not theirs
    private fun memberOf(): Flow<Set<SpaceId>> { /* … */ }
}
```

No Android or Compose in `logic`; pure functions are preferred to classes when there is nothing to inject.

## Tests

- **Contract tests**: one abstract class per interface states the behaviour; each implementation runs it.

```kotlin
abstract class NoteRepositoryContract {
    protected abstract fun repository(): NoteRepository

    @Test fun archivingKeepsTheNoteAndMarksIt() = runTest { /* … */ }
}

@RunWith(RobolectricTestRunner::class) @Config(sdk = [35])
class RoomNoteRepositoryTest : NoteRepositoryContract() {
    override fun repository() = TestData().container.notes   // Room in memory, queries on the calling thread
}
```

  The fake used by ViewModel tests (`FakeNoteRepository`, in `android/app/src/test/…/data/Fakes.kt`) should run the same
  contract, so ViewModel tests rely on true behaviour.
- **Persistence**: what survives a new database on the same file, as `data/RoomRepositoriesTest.kt` does.
- **Atomicity**: a cross-domain operation leaves every relation consistent (no task in a deleted space, no link
  to a missing note), including after restore from the trash.
