package me.pallino.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import me.pallino.data.NoteId
import me.pallino.data.TaskId
import me.pallino.ui.spaces.NEW_SPACE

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
    /** Where a space's settings were opened from (Profile or Spaces), where Back goes. */
    var spaceBack by mutableStateOf(Screen.Profile)
    /** Where the Pomodoro was opened from, where Back goes. */
    var pomodoroBack by mutableStateOf(Screen.Home)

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
     * A note's or a task's page left for the other (a task opened from a note, a note from a task's page), with what
     * Back to it needs: the page opened takes the place of the one it was opened from, which keeps only one way back.
     */
    private class Crossing(
        val screen: Screen, val note: NoteId, val noteBack: Screen, val task: TaskId, val taskBack: Screen, val taskTrail: List<TaskId>,
    )

    /** The notes and tasks left for each other, the last one on top: Back walks them the way they were opened. */
    private val crossings = ArrayDeque<Crossing>()

    private fun crossing() = Crossing(screen, openNote, noteBack, openTask, taskBack, taskTrail.toList())

    /** Back to the note or task page the shown one was opened from, as it was. */
    private fun backAcross() {
        val from = crossings.removeLast()
        openNote = from.note
        noteStartEditing = false
        noteBack = from.noteBack
        openTask = from.task
        taskBack = from.taskBack
        taskTrail.clear()
        taskTrail.addAll(from.taskTrail)
        screen = from.screen
    }

    /** Only a note's or a task's page, or Search over one, can lead back across: anywhere else the way starts anew. */
    private fun startAnewFrom(from: Screen) {
        if (from != Screen.Note && from != Screen.Task && from != Screen.Search) crossings.clear()
    }

    /**
     * Opens note [id] from the page [from]. From a task's page, the note that task was opened from is gone back to,
     * as Back would: opened again on top, the two pages would lead back to each other, never out.
     */
    fun showNote(from: Screen, id: NoteId, edit: Boolean = false) {
        startAnewFrom(from)
        if (from == Screen.Task) {
            val top = crossings.lastOrNull()
            if (taskBack == Screen.Note && top?.screen == Screen.Note && top.note == id && !edit) return backAcross()
            crossings.addLast(crossing())
        }
        openNote = id
        noteStartEditing = edit
        noteBack = from
        screen = Screen.Note
    }

    /** A note linked from the one shown takes its place, with its way back. */
    fun showNoteInstead(id: NoteId) {
        openNote = id
        noteStartEditing = false
        screen = Screen.Note
    }

    /** Opens task [id] from the page [from]; from a note opened from that task's page, goes back to it. */
    fun showTask(from: Screen, id: TaskId) {
        startAnewFrom(from)
        if (from == Screen.Note) {
            val top = crossings.lastOrNull()
            if (noteBack == Screen.Task && top?.screen == Screen.Task && top.task == id) return backAcross()
            crossings.addLast(crossing())
        }
        taskTrail.clear()
        openTask = id
        taskBack = from
        screen = Screen.Task
    }

    /** Back from a note's page; on another page already (a second Back for the same step), does nothing. */
    fun backFromNote() {
        if (screen != Screen.Note) return
        if (noteBack == Screen.Task && crossings.isNotEmpty()) backAcross() else screen = noteBack
    }

    /**
     * Back from a task's page: its parent or subtask it was opened from, else the page it was opened from. On another
     * page already, does nothing: the task's page, closing, can ask for the Back that took it away.
     */
    fun backFromTask() {
        if (screen != Screen.Task) return
        when {
            taskTrail.isNotEmpty() -> openTask = taskTrail.removeAt(taskTrail.lastIndex)
            taskBack == Screen.Note && crossings.isNotEmpty() -> backAcross()
            else -> screen = taskBack
        }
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
