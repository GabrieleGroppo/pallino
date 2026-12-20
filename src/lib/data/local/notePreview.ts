import { NOTE_PREVIEW_CHARS } from '$lib/data/notes/Note';

/** The start of the text a note's header carries, in SQL, from its text [body] (an SQL expression). */
export function notePreviewSql(body: string): string {
	return `substr(${body}, 1, ${NOTE_PREVIEW_CHARS})`;
}
