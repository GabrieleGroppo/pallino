# A screen in MVVM

Search (`ui/SearchViewModel.kt`, `ui/SearchScreen.kt`) was the first screen migrated. Follow its split, not its
transitional details: it reads `repository.current()` synchronously and keeps `SearchResult`, a class without
structural equality, in its state. Both are to be removed in phase 1 of `docs/MVVM.md`.

## Files

`ui/<domain>/<Screen>ViewModel.kt`: `<Screen>UiState`, `<Screen>Action`, the ViewModel and its factory.
`ui/<domain>/<Screen>Screen.kt`: `<Screen>Route`, `<Screen>Screen` and its private composables.
Tests: `app/src/test/java/com/gabriele/pallino/ui/<domain>/<Screen>ViewModelTest.kt` and `<Screen>ScreenTest.kt`.

## State and actions

- `UiState` is a `data class` of immutable values with structural equality: what the screen draws, already
  derived (filtered lists, counts, flags). Models and lists are fine; repositories, lambdas, Compose types and
  classes compared by identity are not.
- It starts as `isLoading = true` (or another explicit empty state): the first frame never reads the repository
  synchronously.
- `Action` is a `sealed interface`, one case per thing the user does; the screen calls `onAction(action)`.
- Text being typed is updated in the ViewModel's state inside `onAction`, at once; never after a write and a
  reload from the repository.
- A message for the toast (with Undo when there is something to undo) is a field of the state; the Route shows it
  through `Toaster` and sends a `MessageShown` action. No `Channel` or `SharedFlow` of one-off events.
- Ids, query and filters needed after process death go in `SavedStateHandle`; drafts that must survive closing the
  app go through a repository (how they are stored is decided in phase 1).

## ViewModel

```kotlin
class NotesViewModel(
    private val notes: NoteRepository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val query = saved.getStateFlow(QUERY, "")
    private val message = MutableStateFlow<String?>(null)

    val uiState: StateFlow<NotesUiState> = combine(query, notes.observeNotes(), message) { q, all, m ->
        NotesUiState(isLoading = false, query = q, notes = all.filter { matches(it, q) }, message = m)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NotesUiState(query = query.value))

    fun onAction(action: NotesAction) {
        when (action) {
            is NotesAction.QueryChanged -> saved[QUERY] = action.query
            is NotesAction.Archive -> viewModelScope.launch {
                notes.archive(action.id)
                message.value = "Archived"
            }
            NotesAction.MessageShown -> message.value = null
        }
    }

    companion object {
        private const val QUERY = "query"
        fun factory(repositories: AppRepositories) = viewModelFactory {
            initializer { NotesViewModel(repositories.notes, createSavedStateHandle()) }
        }
    }
}
```

- Writes are `viewModelScope.launch { repository.operation(...) }`; the result becomes state. Expected failures
  are sealed results mapped to state; an unexpected exception is caught here and becomes a message, not a crash.
- Heavy derivation (ranking, large filters) moves off the main thread with `flowOn(Dispatchers.Default)` on the
  combined flow, with the dispatcher injected.
- A ViewModel never touches `AppStore`, `Spaces`, `Appearance`, `Context` or another ViewModel.

## Scope

Without a navigation library, `viewModel()` called in `Pallino()` (`ui/App.kt`) lives as long as the activity:
right for a screen that keeps its state while you open a result and come back (Search). A ViewModel per item
(a note's page, a task's page) follows the per-entry scope chosen in phase 1 of `docs/MVVM.md`; until then don't
create one without a key and a way to clear it.

## Route and Screen

```kotlin
@Composable
fun NotesRoute(viewModel: NotesViewModel, toaster: Toaster, onOpenNote: (NoteId) -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    state.message?.let { m ->
        LaunchedEffect(m) { toaster.show(m); viewModel.onAction(NotesAction.MessageShown) }
    }
    NotesScreen(state, viewModel::onAction, onOpenNote)
}
```

- The Route is the lifecycle boundary: it collects the state, runs lifecycle effects (`DisposableEffect` for
  "the screen was left", as `SearchRoute` calls `onHidden`) and passes navigation callbacks.
- The Screen takes state, `onAction` and callbacks only. Purely visual state (focus, scroll, an open sheet, the
  keyboard) stays in Compose with `remember`/`rememberSaveable`.
- `ui/App.kt` creates the ViewModel with `viewModel(factory = …)` from `PallinoApp` and swaps the old
  `XScreen(store = store, …)` call for the Route.
- Keep the look as it is and the UI minimal: no always-visible help text or hint paragraphs; explanations go in
  `README.md`. Compact controls (chips, icon buttons with a content description).

## Tests

- ViewModel (plain JUnit, no Robolectric), as in `ui/SearchViewModelTest.kt`: `Dispatchers.setMain(
  StandardTestDispatcher())` in `@Before`, a `ViewModelStore` cleared in `@After`, a fake repository backed by a
  `MutableStateFlow`, `uiState` collected in `backgroundScope` with `UnconfinedTestDispatcher(testScheduler)`,
  then `runCurrent()`/`advanceTimeBy()`. Cover each action, a repository change arriving while the screen is
  shown, and restoring from `SavedStateHandle(mapOf(...))`.
- Screen (Robolectric, `createComposeRule()`), as in `ui/RecentSearchScreenTest.kt`: render the Route or the
  Screen with a fixed state, act on nodes by text or content description, assert what is shown and which
  actions were sent.
- Then the device check on the Pixel 10 emulator (skill `test-devices`).
