package com.gabriele.pallino.logic.search

import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.notes.NoteRepository
import com.gabriele.pallino.data.settings.SearchPreferences
import com.gabriele.pallino.data.settings.SettingsRepository
import com.gabriele.pallino.data.spaces.SpaceRepository
import com.gabriele.pallino.data.tasks.TaskRepository
import com.gabriele.pallino.data.time.TodayRepository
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
