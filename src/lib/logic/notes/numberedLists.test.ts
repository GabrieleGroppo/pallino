import { describe, expect, it } from 'vitest';
import { numberedItem, numberedList, renumbered } from './numberedLists';

const of = (text: string) => {
	const lines = text.split('\n');
	return { line: (i: number) => lines[i], count: lines.length };
};

/** [text] with the list at line [at] counting from [start]. */
function counted(text: string, at: number, start: number): string {
	const { line, count } = of(text);
	const lines = text.split('\n');
	for (const c of renumbered(line, numberedList(line, count, at) ?? [], start).reverse()) lines[c.line] = lines[c.line].slice(0, c.from) + c.insert + lines[c.line].slice(c.to);
	return lines.join('\n');
}

describe('numbered lists', () => {
	it('reads an item: its indent and quote marks, its number, its delimiter', () => {
		expect(numberedItem('3. Three')).toEqual({ lead: '', number: 3, from: 0, to: 1, delim: '.', letters: false });
		expect(numberedItem('  12) x')).toEqual({ lead: '  ', number: 12, from: 2, to: 4, delim: ')', letters: false });
		expect(numberedItem('> 1. In a quote')?.lead).toBe('> ');
		expect(numberedItem('1.5 litres')).toBeNull();
		expect(numberedItem('- one')).toBeNull();
	});

	it('counts on the adjacent items at one level, from the first', () => {
		expect(counted('1. One\n3. Two\n2. New\n4. Three', 0, 1)).toBe('1. One\n2. Two\n3. New\n4. Three');
		expect(counted('1. One\n3. Three', 1, 1)).toBe('1. One\n2. Three');
		expect(counted('4. Four\n9. Five', 1, 4)).toBe('4. Four\n5. Five');
	});

	it('leaves a list after a blank line, a paragraph or another level alone', () => {
		expect(counted('1. A\n2. B\n\n7. Other', 0, 1)).toBe('1. A\n2. B\n\n7. Other');
		expect(counted('1. A\nWords\n5. B', 0, 1)).toBe('1. A\nWords\n5. B');
		// a nested list is its own, and doesn't break its parent's
		expect(counted('1. A\n   1. a\n   5. b\n3. B', 0, 1)).toBe('1. A\n   1. a\n   5. b\n2. B');
		expect(counted('1. A\n   1. a\n   5. b\n3. B', 2, 1)).toBe('1. A\n   1. a\n   2. b\n3. B');
		// another delimiter is another list
		expect(counted('1. A\n5) B', 0, 1)).toBe('1. A\n5) B');
	});

	it('counts in a quote or a callout too', () => {
		expect(counted('> [!NOTE]\n> 1. A\n> 4. B', 1, 1)).toBe('> [!NOTE]\n> 1. A\n> 2. B');
	});
});
