import type { NoteId, SpaceId } from '$lib/data/ids';
import type { NoteType } from '$lib/data/notes/Note';
import type { Snippet } from './snippet';

/*
 * The notes are searched where their text is, in the database's worker: every word somewhere in the title, the text or
 * the #tags, in any case ([hits]). The tasks, which the page has, are the pool's to find (logic/pool/Pool.ts).
 */

/** A note found: what its line shows, and the excerpt where a word is (null when found in the title or a tag). */
export interface NoteHit {
	id: NoteId;
	space: SpaceId;
	title: string;
	type: NoteType;
	archived: boolean;
	pinned: boolean;
	snippet: Snippet | null;
}

/** Whether [hay] has each of [words] (in lower case) in it, in any case. */
export function hits(words: string[], hay: string): boolean {
	const h = hay.toLowerCase();
	return words.every((w) => h.includes(w));
}
