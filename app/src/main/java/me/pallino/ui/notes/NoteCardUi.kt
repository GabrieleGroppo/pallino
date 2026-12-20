package me.pallino.ui.notes

import me.pallino.data.Note
import me.pallino.data.NoteId
import me.pallino.data.NoteType
import me.pallino.data.ProjectId
import me.pallino.data.SpaceId
import me.pallino.data.notes.NoteHeader
import me.pallino.logic.notes.Block
import me.pallino.logic.notes.cardBlocks
import me.pallino.logic.notes.noteHeader
import me.pallino.logic.notes.noteReferences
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
    val createdAt: Instant? = null,
) {
    val isTemplate: Boolean get() = type == NoteType.Template
}

/** [n]'s card, from what its text gives ([NoteHeader]): the start of its text and its tags. */
fun noteCardUi(n: NoteHeader): NoteCardUi = NoteCardUi(
    id = n.id, space = n.space, project = n.projectId, title = n.title, type = n.type, pinned = n.pinned, archived = n.archived,
    blocks = cardBlocks(n.preview, titleLine = null), links = noteReferences(n.preview).links, tags = n.filterTags,
    createdAt = n.createdAt,
)

/** [n]'s card, its text read now: for what has the whole note at hand (Search). */
fun noteCardUi(n: Note): NoteCardUi = noteCardUi(noteHeader(n))
