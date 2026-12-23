package me.pallino.ui.pool

import me.pallino.data.notes.NoteHeader
import me.pallino.logic.notes.dayOfNote

/** What the notes can be narrowed to, besides a space and a project. */
enum class NoteFilter(val label: String, internal val takes: (NoteHeader) -> Boolean) {
    /** Something in them is still to do. */
    ToDo("To do", { it.todoDone < it.todoTotal }),

    /** The notes of the days. */
    Diary("Diary", { dayOfNote(it.title) != null }),
}
