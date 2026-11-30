package com.gabriele.pallino.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.TaskId
import com.gabriele.pallino.ui.spaces.NEW_SPACE

/**
 * Where the app is: the page shown, what it shows, where Back goes from it. [AppViewModel] keeps it, so the page stays
 * when the screen is built again, as the phone turns or the system's theme changes.
 */
class AppNavigation {
    var screen by mutableStateOf(Screen.Tasks)
    var openNote by mutableStateOf(NoteId(""))
    var noteStartEditing by mutableStateOf(false)
    var noteBack by mutableStateOf(Screen.Notes)
    var tasksNoteFilter by mutableStateOf<NoteId?>(null)
    var openTask by mutableStateOf(TaskId(""))
    var taskBack by mutableStateOf(Screen.Tasks)

    /** Task pages opened from task pages (parent ↔ subtask), so Back walks the same way. */
    val taskTrail = mutableStateListOf<TaskId>()
    var openSpace by mutableStateOf(NEW_SPACE)

    /** Where Add was opened from (its +), where closing it goes back to. */
    var addBack by mutableStateOf(Screen.Tasks)

    /**
     * The first tab of the bar, from the left: where the app opens after it was closed, and where Back ends. Tasks until
     * the settings are read ([start]).
     */
    var home by mutableStateOf(Screen.Tasks)
        private set
    private var started = false

    /**
     * The settings are read, and [first] is the first tab of the bar. The app, opened just now, starts there, once; a
     * tab moved later changes only where Back ends, not the page shown.
     */
    fun start(first: Screen) {
        home = first
        if (started) return
        started = true
        // nothing opened meanwhile (a notification opens its page after this)
        if (screen == Screen.Tasks) screen = first
        if (taskBack == Screen.Tasks) taskBack = first
        if (addBack == Screen.Tasks) addBack = first
    }

    /**
     * A page Search was opened from, with what Back from it needs: Search opens other notes and tasks, which take the
     * place of the ones it was opened over.
     */
    private class SearchOrigin(
        val screen: Screen, val note: NoteId, val noteBack: Screen, val task: TaskId, val taskBack: Screen, val taskTrail: List<TaskId>,
    )

    /** The pages Search was opened from, the last one on top: a note found there can be left for Search again. */
    private val searchOrigins = ArrayDeque<SearchOrigin>()

    /** Opens Search from the page shown; on Search already, does nothing. */
    fun openSearch() {
        if (screen == Screen.Search) return
        // only a note's or a task's page can have been opened from Search: anywhere else the way back starts anew
        if (screen != Screen.Note && screen != Screen.Task) searchOrigins.clear()
        searchOrigins.addLast(SearchOrigin(screen, openNote, noteBack, openTask, taskBack, taskTrail.toList()))
        screen = Screen.Search
    }

    /** Back from Search: the page it was opened from, as it was, or [home]. */
    fun backFromSearch(home: Screen) {
        val from = searchOrigins.removeLastOrNull()
        if (from != null) {
            openNote = from.note
            noteStartEditing = false
            noteBack = from.noteBack
            openTask = from.task
            taskBack = from.taskBack
            taskTrail.clear()
            taskTrail.addAll(from.taskTrail)
        }
        screen = from?.screen ?: home
    }
}
