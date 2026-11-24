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
    var screen by mutableStateOf(Screen.Capture)
    var searchBack by mutableStateOf(Screen.Capture)
    var openNote by mutableStateOf(NoteId(""))
    var noteStartEditing by mutableStateOf(false)
    var noteBack by mutableStateOf(Screen.Notes)
    var tasksNoteFilter by mutableStateOf<NoteId?>(null)
    var openTask by mutableStateOf(TaskId(""))
    var taskBack by mutableStateOf(Screen.Tasks)

    /** Task pages opened from task pages (parent ↔ subtask), so Back walks the same way. */
    val taskTrail = mutableStateListOf<TaskId>()
    var openSpace by mutableStateOf(NEW_SPACE)

    /** With the Labs' side menu, where Add was opened from (its + ), where closing it goes back to. */
    var addBack by mutableStateOf(Screen.Tasks)

    /** With the Labs' side menu the app starts on Tasks: done once, not again as the screen is built again. */
    var startedOnHome by mutableStateOf(false)
}
