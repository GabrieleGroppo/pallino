package com.gabriele.pallino.logic

import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteType
import com.gabriele.pallino.data.notes.NoteHeader
import com.gabriele.pallino.logic.notes.writtenTitle
import com.gabriele.pallino.logic.notes.writtenText

/** Empty is a deliberate 'no tags' choice; null means any. */
const val NO_TAG = ""

/**
 * What kind of note a filter shows. Lists have no kind of their own any more: a list is written in a note, and a note
 * of type List (made before) counts as a text note. A filter saved with Lists reads as Any.
 */
enum class NoteKind(val label: String) { Any("Any"), Text("Text notes"), Bookmarks("Bookmarks") }
/** The tab of Notes [kind] is shown in: bookmarks, or the notes (text and lists) for any other. */
fun notesTab(kind: NoteKind): NoteKind = if (kind == NoteKind.Bookmarks) NoteKind.Bookmarks else NoteKind.Text

enum class NotePin(val label: String) { Any("Any"), Pinned("Pinned"), Unpinned("Not pinned") }
enum class NoteContent(val label: String) {
    Any("Any"), Checklist("With a checklist"), Open("With unchecked items"), Done("All items checked"), NoChecklist("No checklist");

    fun matches(note: Note): Boolean = matches { NoteStats(note.body) }

    /** A note with [todos] to-dos outside code, [done] of them ticked. */
    fun matches(todos: Int, done: Int): Boolean = when (this) {
        Any -> true
        Checklist -> todos > 0
        Open -> todos > done
        Done -> todos > 0 && todos == done
        NoChecklist -> todos == 0
    }

    /** With [stats] of the note already read, or read only when they count. */
    fun matches(stats: () -> NoteStats): Boolean {
        if (this == Any) return true
        val stats = stats()
        return when (this) {
            Any -> true
            Checklist -> stats.todos > 0
            Open -> stats.todosOpen > 0
            Done -> stats.todos > 0 && stats.todosOpen == 0
            NoChecklist -> stats.todos == 0
        }
    }
}

fun Note.filterTags(): List<String> {
    return (tags + noteTags("$writtenTitle $writtenText")).distinctBy { it.lowercase() }
}

/** Composable filters for Notes and its archive; templates have their own library. */
data class NoteFilters(
    val kind: NoteKind = NoteKind.Any,
    val pin: NotePin = NotePin.Any,
    val project: String? = null,
    val tag: String? = null,
    val content: NoteContent = NoteContent.Any,
) {
    fun matches(note: Note): Boolean = matches(note, { note.filterTags() }) { NoteStats(note.body) }

    /** A note as a list reads it: its tags and to-dos are already worked out. */
    fun matches(note: NoteHeader): Boolean = !note.isTemplate &&
        (kind == NoteKind.Any || (kind == NoteKind.Bookmarks) == (note.type == NoteType.Bookmark)) &&
        (pin == NotePin.Any || note.pinned == (pin == NotePin.Pinned)) &&
        (project == null || (note.projectId?.value ?: NO_PROJECT) == project) &&
        (tag == null || if (tag == NO_TAG) note.filterTags.isEmpty() else note.filterTags.any { it.equals(tag, true) }) &&
        content.matches(note.todoTotal, note.todoDone)

    /** With [tags] ([filterTags]) and [stats] of [note] already read, or read only when they count. */
    fun matches(note: Note, tags: () -> List<String>, stats: () -> NoteStats): Boolean = !note.isTemplate &&
        (kind == NoteKind.Any || (kind == NoteKind.Bookmarks) == (note.type == NoteType.Bookmark)) &&
        (pin == NotePin.Any || note.pinned == (pin == NotePin.Pinned)) &&
        (project == null || (note.projectId?.value ?: NO_PROJECT) == project) &&
        (tag == null || if (tag == NO_TAG) tags().isEmpty() else tags().any { it.equals(tag, true) }) &&
        content.matches(stats)

    val any: Boolean get() = this != NoteFilters()

    /** Something is chosen besides the tab of Notes ([kind]) and the project, which the menu picks. */
    val anyInTab: Boolean get() = copy(kind = NoteKind.Any, project = null).any

    /**
     * Notes showing [tab] in place of the tab these filters are of: [left] are the filters [tab] had when it was left
     * (none yet: any), the project stays the one shown. What these were goes back with [leaving].
     */
    fun inTab(tab: NoteKind, left: NoteFilters?): NoteFilters = (left ?: NoteFilters()).copy(kind = notesTab(tab), project = project)

    /** These filters as their tab keeps them while the other is shown: without the project, which the menu picks. */
    val leaving: NoteFilters get() = copy(kind = notesTab(kind), project = null)
    /** On All ([toAll]) the projects aren't shown to be picked, so "no project" goes back to any too. */
    fun forOtherSpace(toAll: Boolean = false) = copy(project = project.takeIf { it == NO_PROJECT && !toAll }, tag = tag.takeIf { it == NO_TAG })
    fun keeping(projects: List<String>, tags: List<String>) = copy(
        project = project.takeIf { it == null || it == NO_PROJECT || it in projects },
        tag = tag.takeIf { it == null || it == NO_TAG || tags.any { t -> t.equals(it, true) } },
    )
}
