import { NOTE_PREVIEW_CHARS } from '$lib/data/notes/Note';

/** A bookmark's start: the site's paragraph (a link, a picture, a sentence) and the start of the notes after it. */
const BOOKMARK_PREVIEW_CHARS = 4000;

/**
 * The start of the text a note's header carries, in SQL, for the note [row] names ("new" in a trigger): a list's whole
 * text (its card counts every item), a bookmark's site and the start of its notes, the start of any other.
 */
export function notePreviewSql(row: string): string {
	return `CASE ${row}.type WHEN 'list' THEN ${row}.body WHEN 'bookmark' THEN substr(${row}.body, 1, ${BOOKMARK_PREVIEW_CHARS}) ELSE substr(${row}.body, 1, ${NOTE_PREVIEW_CHARS}) END`;
}
