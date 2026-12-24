import type { NoteHeader } from '$lib/data/notes/Note';
import { dayOfNote, noteName } from '$lib/logic/notes/dayNote';
import { cardPreview, type DrawnBlock } from '$lib/logic/notes/preview';
import type { LocalDate } from '$lib/logic/time';

const textOf = (b: DrawnBlock) => b.segs.map((s) => s.text).join('');

/** A block said on one line (NoteRow.kt, blockLines): a to-do with its circle or tick, a picture in a word. */
function said(b: DrawnBlock): string {
	switch (b.kind) {
		case 'Rule':
			return '';
		case 'Image':
			return 'Picture';
		case 'Code':
			return (b.raw ?? '').split('\n').find((l) => l.trim() !== '')?.trim() ?? '';
		case 'Todo':
			return (b.done ? '✓ ' : '○ ') + textOf(b);
		// a task in the note: its title, as its line keeps it
		case 'Task':
			return `○ ${b.raw ?? ''}`;
		case 'Quote':
			return (b.lines ?? []).map((l) => l.map((s) => s.text).join('')).join(' ');
		default:
			return textOf(b).replace(/\n/g, ' ');
	}
}

/** [note] in a list: its first line, and in one more what follows it. The note of a day is called by it. */
export function noteLines(note: NoteHeader, today: LocalDate): { title: string; text: string } {
	const lines = cardPreview(note)
		.blocks.map(said)
		.filter((l) => l.trim() !== '');
	if (dayOfNote(note.title) != null) return { title: noteName(note.title, today), text: lines.join('  ·  ') };
	return { title: lines[0] ?? (note.title || 'Untitled'), text: lines.slice(1).join('  ·  ') };
}
