import type { NoteId } from '$lib/data/ids';
import type { NoteHeader } from '$lib/data/notes/Note';

export function lastNoteChange(note: NoteHeader, edits: ReadonlyMap<NoteId, number>): number {
	return edits.get(note.id) ?? (note.createdAt ? Date.parse(note.createdAt) || 0 : 0);
}

export function recentNotes(notes: NoteHeader[], edits: ReadonlyMap<NoteId, number>, limit = notes.length): NoteHeader[] {
	return notes
		.map((note) => ({ note, at: lastNoteChange(note, edits) }))
		.sort((a, b) => b.at - a.at)
		.slice(0, limit)
		.map(({ note }) => note);
}
