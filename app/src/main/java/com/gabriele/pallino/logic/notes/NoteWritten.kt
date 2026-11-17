package com.gabriele.pallino.logic.notes

import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteType
import com.gabriele.pallino.logic.bookmarks.BookmarkMarkdown

/**
 * What the user wrote in a text of kind [type]: of a bookmark only its notes, not what the page says (its title and
 * paragraph); of any other note, all of it. The tags, the project and the AI read this.
 */
fun writtenText(type: NoteType, body: String): String = if (type == NoteType.Bookmark) BookmarkMarkdown.notes(body) else body

/** [writtenText] of this note. */
val Note.writtenText: String get() = writtenText(type, body)

/** The title the user wrote: none for a bookmark still titled as its page is. */
val Note.writtenTitle: String get() = if (type == NoteType.Bookmark && hasAutoTitle(this)) "" else title
