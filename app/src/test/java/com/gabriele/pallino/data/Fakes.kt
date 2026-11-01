package com.gabriele.pallino.data

import com.gabriele.pallino.data.notes.NoteRepository
import com.gabriele.pallino.data.settings.SearchPreferences
import com.gabriele.pallino.data.settings.SettingsRepository
import com.gabriele.pallino.data.spaces.SpaceRepository
import com.gabriele.pallino.data.tasks.TaskRepository
import com.gabriele.pallino.data.time.TodayRepository
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.LocalDate

/* Repositories in memory, for ViewModel tests: each keeps its data in a flow the test can set. */

class FakeTaskRepository(tasks: List<Task> = emptyList()) : TaskRepository {
    val tasks = MutableStateFlow(tasks)
    override fun observeTasks() = tasks
}

class FakeNoteRepository(notes: List<Note> = emptyList()) : NoteRepository {
    val notes = MutableStateFlow(notes)
    override fun observeNotes() = notes
}

class FakeSpaceRepository(spaces: List<Space> = emptyList()) : SpaceRepository {
    val spaces = MutableStateFlow(spaces)
    override fun observeSpaces() = spaces
}

class FakeSettingsRepository(search: SearchPreferences = SearchPreferences()) : SettingsRepository {
    val search = MutableStateFlow(search)
    override fun observeSearchPreferences() = search
    override suspend fun recordSearch(query: String) {
        val text = query.trim().takeIf { it.isNotEmpty() } ?: return
        val before = search.value
        search.value = before.copy(recentSearches = (listOf(text) + before.recentSearches.filterNot { it.equals(text, true) }).take(3))
    }
}

class FakeTodayRepository(day: LocalDate = LocalDate.now()) : TodayRepository {
    val today = MutableStateFlow(day)
    override fun observeToday() = today
}
