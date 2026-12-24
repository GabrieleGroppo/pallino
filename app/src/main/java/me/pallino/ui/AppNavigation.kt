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
    var screen by mutableStateOf(Screen.Pool)
    var openNote by mutableStateOf(NoteId(""))
    var noteStartEditing by mutableStateOf(false)
    var openTask by mutableStateOf(TaskId(""))
    var taskBack by mutableStateOf(Screen.Pool)

    /** Task pages opened from task pages (parent ↔ subtask), so Back walks the same way. */
    val taskTrail = mutableStateListOf<TaskId>()
    var openSpace by mutableStateOf(NEW_SPACE)

    /** Opens note [id], from the notes: Back goes to them. */
    fun showNote(id: NoteId, edit: Boolean = false) {
        openNote = id
        noteStartEditing = edit
        screen = Screen.Note
    }

    /** Opens task [id] from the page [from]: the pool, Focus, or the note it is in, which stays as it was for Back. */
    fun showTask(from: Screen, id: TaskId) {
        taskTrail.clear()
        openTask = id
        taskBack = from
        screen = Screen.Task
    }

    /** Back from a note's page; on another page already (a second Back for the same step), does nothing. */
    fun backFromNote() {
        if (screen == Screen.Note) screen = Screen.Pool
    }

    /**
     * Back from a task's page: its parent or subtask it was opened from, else the page it was opened from. On another
     * page already, does nothing: the task's page, closing, can ask for the Back that took it away.
     */
    fun backFromTask() {
        if (screen != Screen.Task) return
        if (taskTrail.isNotEmpty()) {
            openTask = taskTrail.removeAt(taskTrail.lastIndex)
            return
        }
        // a new note was opened to be written: it isn't on the way back
        if (taskBack == Screen.Note) noteStartEditing = false
        screen = taskBack
    }
}
