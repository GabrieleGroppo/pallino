import { NOTE_PREVIEW_CHARS } from '$lib/data/notes/Note';

/** A bookmark's start: the site's paragraph (a link, a picture, a sentence) and the start of the notes after it. */
const BOOKMARK_PREVIEW_CHARS = 4000;

/**
 * The start of the text a note's header carries, in SQL, from the note's kind [type] and its text [body] (SQL
 * expressions): a list's whole text (its card counts every item), a bookmark's site and the start of its notes, the
 * start of any other.
 */
export function notePreviewSql(type: string, body: string): string {
	return `CASE ${type} WHEN 'list' THEN ${body} WHEN 'bookmark' THEN substr(${body}, 1, ${BOOKMARK_PREVIEW_CHARS}) ELSE substr(${body}, 1, ${NOTE_PREVIEW_CHARS}) END`;
}
