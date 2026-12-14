package com.gabriele.pallino.ui.notes

import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.NoteType
import com.gabriele.pallino.data.ProjectId
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.bookmarks.BookmarkPreview
import com.gabriele.pallino.data.notes.NoteHeader
import com.gabriele.pallino.logic.bookmarks.BookmarkMarkdown
import com.gabriele.pallino.logic.notes.Block
import com.gabriele.pallino.logic.notes.cardBlocks
import com.gabriele.pallino.logic.notes.noteHeader
import com.gabriele.pallino.logic.notes.noteReferences
import java.time.Instant

/**
 * What a note's card shows, made ready from the note off the main thread ([noteCardUi]): the card draws it and reads
 * no text of its own.
 */
data class NoteCardUi(
    val id: NoteId,
    val space: SpaceId,
    /** Its project, if any: the card says it where the space goes without saying. */
    val project: ProjectId? = null,
    /** Its name: never shown over its text, only where nothing is written yet, and to TalkBack. */
    val title: String,
    val type: NoteType,
    val pinned: Boolean,
    val archived: Boolean,
    /** Its first blocks ([cardBlocks]): no line of only tags. A first heading leads the card, as the note has no title. */
    val blocks: List<Block> = emptyList(),
    /** What "[words][id]" opens in those blocks. */
    val links: Map<String, String> = emptyMap(),
    /** Every #tag written in it ([filterTags]). */
    val tags: List<String> = emptyList(),
    /** A list with ticks: how many are ticked, of how many. */
    val progress: Pair<Int, Int>? = null,
    /** A bookmark's site: shown instead of the blocks. */
    val bookmark: BookmarkPreview? = null,
    val createdAt: Instant? = null,
) {
    val isTemplate: Boolean get() = type == NoteType.Template
}

/**
 * [n]'s card, from what its text gives ([NoteHeader]): the start of its text, its tags, its to-dos. A list with ticks
 * (or nothing written yet) shows how many are ticked.
 */
fun noteCardUi(n: NoteHeader): NoteCardUi {
    val bookmark = if (n.type == NoteType.Bookmark) BookmarkMarkdown.read(n.preview) else null
    return NoteCardUi(
        id = n.id, space = n.space, project = n.projectId, title = n.title, type = n.type, pinned = n.pinned, archived = n.archived,
        blocks = if (bookmark != null) emptyList() else cardBlocks(n.preview, titleLine = null),
        links = if (bookmark != null) emptyMap() else noteReferences(n.preview).links,
        tags = n.filterTags,
        progress = if (n.type == NoteType.List && (n.todoTotal > 0 || n.preview.isBlank())) n.todoDone to n.todoTotal else null,
        bookmark = bookmark, createdAt = n.createdAt,
    )
}

/** [n]'s card, its text read now: for what has the whole note at hand (Search). */
fun noteCardUi(n: Note): NoteCardUi = noteCardUi(noteHeader(n))
