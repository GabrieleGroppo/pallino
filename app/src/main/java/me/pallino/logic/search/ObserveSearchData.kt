package me.pallino.logic.search

import me.pallino.data.Note
import me.pallino.data.Space
import me.pallino.data.Task
import me.pallino.data.notes.NoteRepository
import me.pallino.data.settings.SearchPreferences
import me.pallino.data.settings.SettingsRepository
import me.pallino.data.spaces.SpaceRepository
import me.pallino.data.tasks.TaskRepository
import me.pallino.data.time.TodayRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.LocalDate

/** Everything Search looks through. */
data class SearchData(
    val tasks: List<Task> = emptyList(),
    val notes: List<Note> = emptyList(),
    val spaces: List<Space> = emptyList(),
    val preferences: SearchPreferences = SearchPreferences(),
    val today: LocalDate = LocalDate.now(),
)

/** Tasks, notes, spaces, Search's preferences and today, together. Spaces have ids, so each can change on its own. */
class ObserveSearchData(
    private val tasks: TaskRepository,
    private val notes: NoteRepository,
    private val spaces: SpaceRepository,
    private val settings: SettingsRepository,
    private val today: TodayRepository,
) {
    operator fun invoke(): Flow<SearchData> = combine(
        tasks.observeTasks(), notes.observeNotes(), spaces.observeSpaces(), settings.observeSearchPreferences(), today.observeToday(),
        ::SearchData,
    )
}
