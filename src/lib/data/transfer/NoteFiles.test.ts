import { describe, expect, it } from 'vitest';
import type { NoteId, SpaceId } from '$lib/data/ids';
import type { Note } from '$lib/data/notes/Note';
import { noteMarkdown, notePallino, parseNoteMarkdown } from './NoteFiles';

/* The cases of NoteLanguageTest.kt and the Markdown tests of the app (noteMarkdown). */

const note = (title: string, body: string, type: Note['type'] = 'note'): Note => ({
	id: 'n-1' as NoteId,
	space: 's-1' as SpaceId,
	title,
	body,
	pinned: false,
	tags: [],
	projectId: null,
	type,
	archived: false,
	createdAt: null
});

describe('noteMarkdown', () => {
	it('is its text as it was written, without the name kept apart', () => {
		const text = '- Privacy ==trade-offs==\n- [ ] Ask _Rossi_ about **datasets**, ~~soon~~\n\n| a | b |\n| - | - |\n\n$$\nx^2\n$$\n\n> [!TIP] Mind';
		expect(noteMarkdown(note('Thesis ideas', text))).toBe(text + '\n');
	});

	it('comes back from a .pallino file byte for byte', () => {
		const text = 'a) one\n\n> [!NOTE]- T\n> ==x==\n\n```mermaid\ngraph TD\n```\n\n[^1]: ~~y~~ $z$ \\(w\\)';
		expect(parseNoteMarkdown(notePallino(note('T', text), [], null))).toMatchObject({ title: 'T', body: text });
	});

	it('never has two headings', () => {
		expect(noteMarkdown(note('Meeting', '# Agenda\n\n- budget'))).toBe('# Agenda\n\n- budget\n');
		expect(noteMarkdown(note('Meeting', 'Monday\n\n# Agenda'))).toBe('Monday\n\n# Agenda\n');
		expect(noteMarkdown(note('Agenda', '# Agenda\n- budget'))).toBe('# Agenda\n- budget\n');
		const words = note('Ideas for the charity…', 'Ideas for the charity dinner menu\n- risotto');
		expect(noteMarkdown(words)).toBe('Ideas for the charity dinner menu\n- risotto\n');
	});
});
