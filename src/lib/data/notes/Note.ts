import type { NoteId, ProjectId, SpaceId } from '$lib/data/ids';

/**
 * What a note is, saved with it ("type" in the database, the backup and the .pallino front matter): text, or a
 * list, bookmark or reusable Markdown template. A list's body is Markdown too (one "- " or "- [ ] " per item).
 */
export type NoteType = 'note' | 'list' | 'template' | 'bookmark';

/** The type written as [key]; anything else (or nothing, as in older files) is a plain note. */
export function noteTypeOf(key: string | null | undefined): NoteType {
	const k = (key ?? '').trim().toLowerCase();
	return k === 'list' || k === 'template' || k === 'bookmark' ? k : 'note';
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
	/** In the archive: out of Notes, still searched. */
	archived: boolean;
	/** When the note was made, ISO-8601 (an Instant); null for notes from before it was kept. */
	createdAt: string | null;
}

export type NewNote = Omit<Note, 'id' | 'createdAt' | 'tags'> & { tags?: string[] };

export const isTemplate = (n: Note) => n.type === 'template';
