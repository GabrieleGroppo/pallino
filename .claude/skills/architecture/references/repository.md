# Repositories, adapters and use cases

Today `data/Repositories.kt` holds transitional interfaces over `AppStore` (`AppRepositories`): synchronous
`current()`, writes that aren't `suspend`, spaces by index, `delete(): Long?`. Phase 1 of `docs/MVVM.md` brings
them to the shape below; a new or changed interface takes that shape directly.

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

## The transitional adapter over AppStore

`data/<domain>/store/Store<Domain>Repository.kt`. The screens not yet migrated mutate the same `AppStore` lists,
so the adapter calls `AppStore` on the main thread and never on an I/O dispatcher:

```kotlin
class StoreNoteRepository(
    private val store: AppStore,
    private val main: CoroutineDispatcher = Dispatchers.Main.immediate,
) : NoteRepository {
    override fun observeNotes(space: SpaceId?) =
        snapshotFlow { store.notes.filter { space == null || it.space == space.legacyIndex() }.map { it.toModel() } }
    override suspend fun archive(id: NoteId, archived: Boolean) =
        withContext(main) { store.archiveNote(id.value, archived) }
    // …
}
```

`legacyIndex()` and `toModel()` stand for the adapter's private translations between today's Int ids and space
indices and the opaque ids; nothing outside the adapter decodes an id.

- `snapshotFlow` (Compose runtime) is allowed here and nowhere else in `data`.
- The adapter only translates: rules stay in `AppStore` until the domain moves to Room. It keeps no copy of the
  data of its own.
- While spaces are referred to by position (deleting one renumbers the others), anything that combines spaces
  with tasks or notes reads them in one snapshot, as `AppRepositories.search` does. Once space ids are stable,
  such an aggregate becomes a use case.
- Wire it once in `AppRepositories` (made by `PallinoApp`): `val notes: NoteRepository = StoreNoteRepository(store)`.
  Swapping in the Room implementation later changes that line only.

## Operations across domains

Deleting or moving a space, restoring from the trash and importing touch several domains. Each is one method on
the domain that owns it (`SpaceRepository.delete(id, moveTo)`), atomic in the data layer: today one `AppStore`
call (`deleteSpace`), with Room one `withTransaction { }` over the DAOs involved. A ViewModel or use case never
performs several writes in a row to keep relations consistent.

## Use cases

`logic/<domain>/<Verb><Noun>.kt`, when logic combines several repositories or is shared by several ViewModels:

```kotlin
class ObserveSearchData(
    private val tasks: TaskRepository, private val notes: NoteRepository,
    private val spaces: SpaceRepository, private val settings: SettingsRepository,
) {
    operator fun invoke(): Flow<SearchData> =
        combine(tasks.observeTasks(), notes.observeNotes(), spaces.observeSpaces(), settings.observeSearch(), ::SearchData)
}
```

No Android or Compose in `logic`; pure functions are preferred to classes when there is nothing to inject.

## Tests

- **Contract tests**: one abstract class per interface states the behaviour; each implementation runs it.

```kotlin
abstract class NoteRepositoryContract {
    protected abstract fun repository(): NoteRepository
    /** Lets changes reach observers (Snapshot.sendApplyNotifications() for the AppStore adapter). */
    protected open fun settle() {}

    @Test fun archivingKeepsTheNoteAndMarksIt() = runTest { /* … */ }
}

@RunWith(RobolectricTestRunner::class) @Config(sdk = [35])
class StoreNoteRepositoryTest : NoteRepositoryContract() {
    // Robolectric runs the test on the main thread, so the adapter's Dispatchers.Main.immediate doesn't dispatch
    override fun repository() = StoreNoteRepository(AppStore(SqlitePersistence(ApplicationProvider.getApplicationContext())))
    override fun settle() = Snapshot.sendApplyNotifications()
}
```

  The fake used by ViewModel tests (`FakeNoteRepository`, in `app/src/test/…/data/<domain>/`) runs the same
  contract, so ViewModel tests rely on true behaviour. The Room implementation will run it too.
- **Persistence**: what survives a new store/database on the same file, as `data/RepositoriesTest.kt` does.
- **Atomicity**: a cross-domain operation leaves every relation consistent (no task in a deleted space, no link
  to a missing note), including after restore from the trash.
