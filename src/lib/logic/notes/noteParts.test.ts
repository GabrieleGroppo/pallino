import { describe, expect, it } from 'vitest';
import { moveParts, noteParts } from './noteParts';
import { DONE_LAST } from './noteLists';

const chunks = (text: string) => noteParts(text).map(({ from, to }) => text.slice(from, to));
const moved = (text: string, first: number, last: number, gap: number) => {
	const edit = moveParts(text, noteParts(text), first, last, gap);
	if (!edit) return text;
	const { from, to, insert } = edit.changes;
	const result = text.slice(0, from) + insert + text.slice(to);
	expect(result.slice(edit.start).startsWith(chunks(text)[first])).toBe(true);
	return result;
};

describe('reordering pieces of a note', () => {
	it('moves either way without dropping whitespace, blank lines, or the end of the document', () => {
		const text = '\nOne\n  \nTwo\nThree\n';
		expect(moved(text, 0, 0, 3)).toBe('\nTwo\nThree\n  \nOne\n');
		expect(moved(text, 1, 2, 0)).toBe('\nTwo\nThree\n  \nOne\n');
		expect(moved(text, 0, 1, 3)).toBe('\nThree\nOne\n  \nTwo\n');
		expect(moved('One\nTwo', 1, 1, 0)).toBe('Two\nOne');
		for (const gap of [0, 1, 2]) expect(moved(text, 0, 1, gap)).toBe(text);
	});

	it('keeps fenced text, math, tables, quotes and adjacent callouts intact', () => {
		const parts = [
			'# Section', '~~~ts\nconst n = 1;\n\n- string\n~~~', '$$\nx + y\n$$',
			'| a | b |\n| --- | --- |\n| c | d |', '> one\n> two', '> [!TIP] Supplies\n> first\n>\n> last',
			'> [!NOTE] Next\n> body', 'End'
		];
		expect(chunks(parts.join('\n'))).toEqual(parts);
		expect(chunks('Before\n~~~\ntext\n- one')).toEqual(['Before']);
	});

	it('moves children with the parent and keeps automatically sorted checklists together', () => {
		const parts = ['1. A\n   detail\n   - child', '2. B', DONE_LAST + '\n- [ ] Open\n- [x] Done', 'End'];
		expect(chunks(parts.join('\n\n'))).toEqual(parts);
		expect(chunks('- A\n  - B\n- C')).toEqual(['- A\n  - B', '- C']);
	});
});
