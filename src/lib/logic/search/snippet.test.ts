import { describe, expect, it } from 'vitest';
import { snippet, snippetPieces } from './snippet';

describe('a search result excerpt', () => {
	it('is the line where the first word is found, without its Markdown mark', () => {
		const s = snippet('# Title\n\n- [ ] call the plumber about the leak\n- buy milk', ['plumber']);
		expect(s?.text).toBe('call the plumber about the leak');
		expect(snippetPieces(s!)).toEqual([
			{ text: 'call the ', marked: false },
			{ text: 'plumber', marked: true },
			{ text: ' about the leak', marked: false }
		]);
	});

	it('marks every word searched, in any case', () => {
		const s = snippet('Budget and BUDGETING for the budget review', ['budget', 'review']);
		expect(s?.marks.map(([a, b]) => s.text.slice(a, b))).toEqual(['Budget', 'BUDGET', 'budget', 'review']);
	});

	it('is cut around the word in a long line, from the start of a word', () => {
		const words = Array.from({ length: 80 }, (_, i) => `word${i}`).join(' ');
		const s = snippet(`${words} needle ${words}`, ['needle'])!;
		expect(s.text.startsWith('…word')).toBe(true);
		expect(s.text.endsWith('…')).toBe(true);
		expect(s.text.length).toBeLessThan(160);
		const [a, b] = s.marks[0];
		expect(s.text.slice(a, b)).toBe('needle');
	});

	it('takes the word found first in the text, whichever was typed first', () => {
		expect(snippet('alpha\nbeta gamma', ['gamma', 'alpha'])?.text).toBe('alpha');
	});

	it('is null when no word is in the text', () => {
		expect(snippet('nothing here', ['title'])).toBeNull();
		expect(snippet('anything', [])).toBeNull();
	});

	it('joins marks that overlap', () => {
		const s = snippet('the budget', ['bud', 'budget'])!;
		expect(s.marks).toEqual([[4, 10]]);
	});
});
