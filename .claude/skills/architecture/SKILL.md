---
name: architecture
description: Pallino's rules for designing Kotlin code consistently - which package a class goes in (ui, logic, data, by domain), how to shape models, ids, repository interfaces and their adapters, use cases, ViewModels with UiState and actions, Room entities and DAOs, and import/export formats, and how to test each. Use before creating or changing a class, interface, model, ViewModel, repository, use case, entity, DAO, parser or serializer; when migrating a screen from AppStore to MVVM; when moving code between packages; or when reviewing such a change.
---

# Pallino's architecture

`docs/MVVM.md` holds the decisions and the migration phases, and it wins over this skill: if they disagree, follow
the document and fix the skill in the same change. This skill turns the document into placements, names, shapes
and checklists. Code written before the migration doesn't follow it yet (flat `ui/`, `logic/`, `data/`,
`AppStore` everywhere): don't copy its shape into new code, and don't rewrite it outside its phase.

Read the reference for the part you're touching:

| Work | Reference |
|------|-----------|
| A screen: ViewModel, UiState, actions, Route/Screen, their tests | `references/screen.md` |
| A repository interface, its AppStore adapter, use cases, cross-domain operations, contract tests | `references/repository.md` |
| Room: entities, DAOs, database, migrations, the legacy importer (phase 9; no Room before) | `references/room.md` |
| `.pallino`, Markdown, zip, backup JSON, import and restore | `references/transfer.md` |

## Where things go

Layer first, then domain (`notes`, `tasks`, `spaces`, `settings`, `search`…), under `com.gabriele.pallino`:

| Package | Holds | May import |
|---------|-------|------------|
| `ui/<domain>` | `<Screen>Route`, `<Screen>Screen`, `<Screen>ViewModel`, `<Screen>UiState`, `<Screen>Action` | `logic`, `data/<domain>` models and interfaces, `ui/theme`, `ui/components` |
| `ui/theme`, `ui/components` | palettes, `Ink`, `Brand`, appearance, shared composables | Compose |
| `logic/<domain>` | pure rules, parsers of what the user writes, use cases | `data/<domain>` models and interfaces, `java.time` |
| `data/<domain>` | the domain's models, ids and `<Domain>Repository` interface | Kotlin, coroutines `Flow`, `java.time` |
| `data/<domain>/store` | `Store<Domain>Repository`, the transitional adapter over `AppStore` | `data/legacy`, Compose runtime (`snapshotFlow`) |
| `data/<domain>/local` | Room entities, DAOs, mappers, `Room<Domain>Repository` (phase 9) | Room |
| `data/<domain>/remote` | remote sources, DTOs (future) | network client |
| `data/transfer` | parsers and serializers of files, transfer models, importers | `data/<domain>` models and interfaces |
| `data/legacy` | `AppStore`, `SqlitePersistence`, `Persistence`, the legacy importer | until they are replaced |
| `notify` | notifications, alarms, receivers | repositories through the app container |
| root | `PallinoApp` (the container: one instance of each repository, `Clock`, app scope), `MainActivity` | everything, to wire it |

Never: `ui` or `logic` importing `store`, `local`, `remote`, `legacy`, `AppStore`, `androidx.room` or
`android.database`; `data` or `logic` importing Compose (`androidx.compose.*`), except in `store` adapters.
Not yet migrated and tolerated until their phase: screens taking `store: AppStore`, the `Spaces` and `Appearance`
globals and the colours in `data/Models.kt`, the flat `data/Repositories.kt`.

## Names

| Kind | Name |
|------|------|
| Repository interface / AppStore adapter / Room implementation | `NoteRepository` / `StoreNoteRepository` / `RoomNoteRepository` |
| Id of a domain | `NoteId`, `TaskId`, `SpaceId` |
| Room table row, DAO | `NoteEntity`, `NoteDao` |
| Use case | verb + noun, `operator fun invoke`: `UseTemplate`, `ObserveSearchData` |
| Screen | `NotesUiState`, `NotesAction`, `NotesViewModel`, `NotesRoute`, `NotesScreen` |
| Expected outcome of an operation | sealed interface named for it: `RenameSpaceResult` |
| File format | `<Format>Reader` / `<Format>Writer`, transfer model `<Format>Contents` |
| Tests | `NoteRepositoryContract` (abstract), `StoreNoteRepositoryTest`, `FakeNoteRepository`, `NotesViewModelTest` |

One public top-level type per file, named after it; a sealed hierarchy, its UiState and actions may share a file
with their ViewModel.

## Shaping a new type

- **Models**: immutable `data class` with `val`s and immutable collections; no Compose, Android or Room type;
  no colours, labels or formatting (those are in `ui`). Identity is an id, never a position in a list; order is
  its own field. Dates are absolute (`LocalDate`, `LocalDateTime`, `LocalTime`): "today" is computed from an
  injected `java.time.Clock`, never stored.
- **Ids**: opaque `@JvmInline value class XId(val value: String)` per domain. Until Room, the adapter encodes
  today's Int ids and space indices in them; nobody else parses or orders them.
- **Repository interfaces**: `observe…(): Flow<…>` for what a screen shows; `suspend` functions for one-shot
  reads and for writes, safe to call from the main thread; named after what the user does (`complete`,
  `snooze`, `useTemplate`, `archive`), not after tables. Expected failures are sealed results; backend types and
  exceptions never cross the interface. No new synchronous `current()`.
- **Use cases**: only when logic combines several repositories or is shared by several ViewModels; a class
  that forwards one repository call is not needed.
- **Dependencies**: constructor parameters, wired once in `PallinoApp`. No `object` or top-level `var` holding
  application state; `Clock` and dispatchers are injected so tests control them.
- **Cross-domain writes** (deleting or moving a space, restore, import) are one method of the owning domain,
  atomic in the data layer. A ViewModel never sequences several writes to keep data consistent.

## Before calling it done

1. Tests at the layer you changed: ViewModel with a fake repository, repository contract, parser fixtures
   (see the references); `scripts/check.sh` passes (tests and lint).
2. App behaviour or UI changed: check the flow on the Pixel 10 emulator (AVD `Pixel_10`) with the
   `test-devices` skill, as `AGENTS.md` asks, and report build, device and test data left.
3. A phase step finished: add its record to `docs/MVVM.md` like the Search one (what moved, tests, device
   check). User-visible changes also go in `README.md`; `docs/BACKLOG.md` loses what was built.
4. One commit per feature or fix, with the user's Git identity (`git config user.name`/`user.email`) and no
   AI co-author lines.
