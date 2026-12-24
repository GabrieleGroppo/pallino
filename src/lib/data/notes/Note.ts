import type { NoteId, ProjectId, SpaceId } from '$lib/data/ids';

/**
 * What a note is, saved with it ("type" in the database, the backup and the .pallino front matter): text, or a
 * template of earlier versions, out of the lists ([putAway]). Any other type read is a note.
 */
export type NoteType = 'note' | 'template';

/** The type written as [key]; anything else (or nothing, as in older files) is a plain note. */
export function noteTypeOf(key: string | null | undefined): NoteType {
	return (key ?? '').trim().toLowerCase() === 'template' ? 'template' : 'note';
}

/** A note: a title, a Markdown body and its tags (kept apart from the text). */
export interface Note {
	id: NoteId;
	space: SpaceId;
	title: string;
	body: string;
	pinned: boolean;
	tags: string[];
	projectId: ProjectId | null;
	type: NoteType;
	/** Put away in an earlier version: out of the lists ([putAway]), until it is taken out. */
	archived: boolean;
	/** When the note was made, ISO-8601 (an Instant); null for notes from before it was kept. */
	createdAt: string | null;
}

/**
 * A note without its text: what a card, a count, a filter or a picker needs. A list holds every note this way, so
 * what it costs depends on how many notes there are, not on how much is written in them.
 */
export interface NoteHeader extends Omit<Note, 'body'> {
	/** The start of the text, enough for a card ([NOTE_PREVIEW_CHARS]). */
	preview: string;
	/** The tags it is listed under: its own and the #tags written in it (filterTags), worked out as it was saved. */
	filterTags: string[];
	/** Its to-dos, and how many are done. */
	todoTotal: number;
	todoDone: number;
}

/** How many notes a space has in a project (or none), without the ones [putAway]. */
export interface NoteCount {
	space: SpaceId;
	project: ProjectId | null;
	count: number;
}

/** How much of a text a header carries: one more than a card shows, so the card knows there is more. */
export const NOTE_PREVIEW_CHARS = 701;

export type NewNote = Omit<Note, 'id' | 'createdAt' | 'tags'> & { tags?: string[] };

/** A note archived and a template saved, while there is no page for them: not among the others, but found by their words. */
export const putAway = (n: Pick<Note, 'archived' | 'type'>) => n.archived || n.type === 'template';
