import { describe, expect, it } from 'vitest';
import type { NoteId, SpaceId } from '$lib/data/ids';
import type { Note } from '$lib/data/notes/Note';
import { noteMarkdown, parseNoteMarkdown, portableMarkdown } from './NoteFiles';

/* The cases of NoteLanguageTest.kt and the Markdown tests of the app (portableMarkdown, noteMarkdown). */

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

describe('portableMarkdown', () => {
	it('keeps only the text of ==highlight== and _underline_; ___both___ stays bold', () => {
		expect(portableMarkdown('==marked==')).toBe('marked');
		expect(portableMarkdown('plain _underline_')).toBe('plain underline');
		expect(portableMarkdown('___both___ and _x_')).toBe('__both__ and x');
	});

	it('leaves words with marks around them, code, formulas and web addresses as they are', () => {
		expect(portableMarkdown('a == 1 and b == 2')).toBe('a == 1 and b == 2');
		expect(portableMarkdown('x==1\ny==2')).toBe('x==1\ny==2');
		expect(portableMarkdown('snake_case stays')).toBe('snake_case stays');
		expect(portableMarkdown('`==a== _b_` ==c==')).toBe('`==a== _b_` c');
		expect(portableMarkdown('==a==\n```\n==b== _c_\n```')).toBe('a\n```\n==b== _c_\n```');
		expect(portableMarkdown('$a_b_c$ _')).toBe('$a_b_c$ _');
		expect(portableMarkdown('$$\n_a_\n$$')).toBe('$$\n_a_\n$$');
		expect(portableMarkdown('https://x.org/_a_/b ==hi== [w](https://y.org/_c_)')).toBe('https://x.org/_a_/b hi [w](https://y.org/_c_)');
	});
});

describe('noteMarkdown', () => {
	it('is clean for other apps, under the title written apart', () => {
		const md = noteMarkdown(note('Thesis ideas', '- Privacy ==trade-offs==\n- [ ] Ask _Rossi_ about **datasets**, *soon*\nsnake_case stays'));
		expect(md).toBe('# Thesis ideas\n\n- Privacy trade-offs\n- [ ] Ask Rossi about **datasets**, *soon*\nsnake_case stays\n');
		expect(parseNoteMarkdown(md).title).toBe('Thesis ideas');
	});

	it('never has two headings', () => {
		expect(noteMarkdown(note('Meeting', '# Agenda\n\n- budget'))).toBe('# Agenda\n\n- budget\n');
		expect(noteMarkdown(note('Meeting', 'Monday\n\n# Agenda'))).toBe('Monday\n\n# Agenda\n');
		expect(noteMarkdown(note('Agenda', '# Agenda\n- budget'))).toBe('# Agenda\n- budget\n');
		const words = note('Ideas for the charity…', 'Ideas for the charity dinner menu\n- risotto');
		expect(noteMarkdown(words)).toBe('Ideas for the charity dinner menu\n- risotto\n');
	});
});
