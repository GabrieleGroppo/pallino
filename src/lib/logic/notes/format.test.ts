import { describe, expect, it } from 'vitest';
import { blockEdit, insertBlock, lineKind, linkEdit, marksAt, outOfQuote, toggleLines, toggleMark, type LineKind, type Mark, type TextEdit } from './format';

/** The text with the selection between [ and ]… as "a ‹word› b"; a cursor is "a ‹›b". */
function read(s: string): [string, number, number] {
	const from = s.indexOf('‹');
	const to = s.indexOf('›') - 1;
	return [s.replace('‹', '').replace('›', ''), from, to];
}
function apply(text: string, e: TextEdit): string {
	const next = text.slice(0, e.from) + e.insert + text.slice(e.to);
	return `${next.slice(0, e.start)}‹${next.slice(e.start, e.end)}›${next.slice(e.end)}`;
}
const mark = (s: string, m: Mark) => {
	const [t, a, b] = read(s);
	return apply(t, toggleMark(t, a, b, m));
};
const lines = (s: string, k: LineKind) => {
	const [t, a, b] = read(s);
	return apply(t, toggleLines(t, a, b, k));
};

describe('marks around words', () => {
	it('go around the words selected, and off again', () => {
		expect(mark('a ‹word› b', 'bold')).toBe('a **‹word›** b');
		expect(mark('a **‹word›** b', 'bold')).toBe('a ‹word› b');
		expect(mark('a ‹**word**› b', 'bold')).toBe('a ‹word› b');
		expect(mark('a ‹word› b', 'italic')).toBe('a *‹word›* b');
		// written with "_" they are the same marks
		expect(marksAt('a _word_ b', 3, 7)).toEqual(['italic']);
		expect(marksAt('a __word__ b', 4, 8)).toEqual(['bold']);
		expect(mark('a `‹word›` b', 'code')).toBe('a ‹word› b');
	});
	it('are one inside the other: italic in bold, and each taken off alone', () => {
		expect(mark('**‹word›**', 'italic')).toBe('***‹word›***');
		expect(mark('***‹word›***', 'italic')).toBe('**‹word›**');
		expect(mark('***‹word›***', 'bold')).toBe('*‹word›*');
		expect(mark('*‹word›*', 'bold')).toBe('***‹word›***');
		// what other apps write is of the words
		expect(mark('‹==word==›', 'bold')).toBe('**‹==word==›**');
	});
	it('with nothing selected are the word the cursor is in, or a pair to write in', () => {
		expect(mark('a wo‹›rd b', 'bold')).toBe('a **wo‹›rd** b');
		expect(mark('a ‹› b', 'bold')).toBe('a **‹›** b');
		expect(mark('a **‹›** b', 'bold')).toBe('a ‹› b');
		expect(mark('a **two wo‹›rds** b', 'bold')).toBe('a two wo‹›rds b');
		expect(mark('‹›', 'code')).toBe('`‹›`');
	});
	it('end with their line, and leave what starts it', () => {
		expect(mark('‹- [ ] one\n- [ ] two›', 'bold')).toBe('- [ ] **‹one**\n- [ ] **two›**');
		expect(mark('- [ ] ‹**one**\n- [ ] **two**›', 'bold')).toBe('- [ ] ‹one\n- [ ] two›');
		// some have it, some don't: all have it
		expect(mark('‹**one**\ntwo›', 'bold')).toBe('‹**one**\n**two›**');
	});
	it('are not in snake_case, nor what a backslash or `code` keeps', () => {
		expect(marksAt('a snake_case_name b', 10, 10)).toEqual([]);
		expect(marksAt('a \\*not\\* b', 5, 5)).toEqual([]);
		expect(marksAt('a `**not**` b', 7, 7)).toEqual(['code']);
		expect(marksAt('a ***both*** b', 6, 6)).toEqual(['bold', 'italic']);
		expect(marksAt('* a list * of stars', 6, 6)).toEqual([]);
	});
});

describe('what starts a line', () => {
	it('is put, changed and taken off', () => {
		expect(lines('wo‹›rd', 'h2')).toBe('## wo‹›rd');
		expect(lines('## wo‹›rd', 'h2')).toBe('wo‹›rd');
		expect(lines('## wo‹›rd', 'h1')).toBe('# wo‹›rd');
		expect(lines('### wo‹›rd', 'text')).toBe('wo‹›rd');
		expect(lines('- wo‹›rd', 'todo')).toBe('- [ ] wo‹›rd');
		expect(lines('- [x] wo‹›rd', 'bullet')).toBe('- wo‹›rd');
		expect(lines('‹›', 'todo')).toBe('- [ ] ‹›');
	});
	it('is the same for every line selected; numbers count them; empty ones stay empty', () => {
		expect(lines('‹one\n\ntwo›', 'number')).toBe('1. ‹one\n\n2. two›');
		expect(lines('‹- one\n- two›', 'number')).toBe('1. ‹one\n2. two›');
		expect(lines('‹1. one\n2. two›', 'number')).toBe('‹one\ntwo›');
		expect(lines('‹- one\ntwo›', 'bullet')).toBe('- ‹one\n- two›');
		// a ticked box stays ticked when the others become to-dos
		expect(lines('‹- [x] one\ntwo›', 'todo')).toBe('- [x] ‹one\n- [ ] two›');
	});
	it('keeps the indent of a list, and what is quoted', () => {
		expect(lines('  - wo‹›rd', 'todo')).toBe('  - [ ] wo‹›rd');
		expect(lines('> wo‹›rd', 'bullet')).toBe('- wo‹›rd');
		expect(lines('‹one\n\ntwo›', 'quote')).toBe('> ‹one\n> \n> two›');
		expect(lines('‹> one\n> two›', 'quote')).toBe('‹one\ntwo›');
	});
	it('a quote has words in it, and nothing else', () => {
		expect(lines('- it‹›em', 'quote')).toBe('> it‹›em');
		expect(lines('  ## ti‹›tle', 'quote')).toBe('> ti‹›tle');
		expect(lines('> - it‹›em', 'todo')).toBe('- [ ] it‹›em');
		expect(lines('> - it‹›em', 'quote')).toBe('- it‹›em');
		expect(lines('> > wo‹›rd', 'h2')).toBe('## wo‹›rd');
		expect(lineKind('> - item')).toBe('quote');
	});
	it('a quote leaves out the blocks among the lines selected, and the empty lines beside them', () => {
		const text = 'one\n\ntwo\n\n```\ncode\n```\n\nthree';
		const code = (i: number) => i >= 4 && i <= 6;
		expect(toggleLines(text, 0, text.length, 'quote', code).insert).toBe('> one\n> \n> two\n\n```\ncode\n```\n\n> three');
		expect(toggleLines('```\ncode\n```', 0, 0, 'quote', () => true).insert).toBe('```\ncode\n```');
	});
	it('is known', () => {
		expect(['# a', '## a', '##### a', '- a', '* a', '1. a', '- [ ] a', '- [x] a', '> a', 'a', '#tag', '-a'].map((l) => lineKind(l))).toEqual(
			['h1', 'h2', 'h3', 'bullet', 'bullet', 'number', 'todo', 'todo', 'quote', 'text', 'text', 'text']
		);
	});
});

describe('links and blocks', () => {
	it('a link waits for its address, or for its words', () => {
		const at = (s: string) => {
			const [t, a, b] = read(s);
			return apply(t, linkEdit(t, a, b));
		};
		expect(at('see ‹the page› now')).toBe('see [the page](‹https://›) now');
		expect(at('see ‹https://example.com/a› now')).toBe('see [‹›](https://example.com/a) now');
		expect(at('see ‹› now')).toBe('see [‹›](https://) now');
	});
	it('a picture is on a line of its own, the cursor after it', () => {
		const at = (line: string, before: string | null, after: string | null) => apply(line, insertBlock(line, before, after, '![](img/x.webp)'));
		expect(at('', null, null)).toBe('![](img/x.webp)\n‹›');
		expect(at('words', null, 'more')).toBe('words\n\n![](img/x.webp)\n‹›\n');
		expect(at('- ', 'one', '')).toBe('\n![](img/x.webp)\n‹›');
	});
	it('a quote holds no blocks: one goes under it, or takes its words out', () => {
		const at = (text: string, before: string | null, after: string | null, b: Parameters<typeof blockEdit>[3]) => apply(text, outOfQuote(text, before, after, (l, x, y) => blockEdit(l, x, y, b)));
		expect(at('> words', '> above', '> below', 'rule')).toBe('> words\n\n---\n‹›\n');
		expect(at('> ', '> above', null, 'code')).toBe('\n```\n‹›\n```\n');
		expect(at('> a\n> > b', null, 'End', 'code')).toBe('```\n‹a\nb›\n```\n');
	});
	it('a block has the empty lines it needs around it', () => {
		const at = (line: string, before: string | null, after: string | null, b: Parameters<typeof blockEdit>[3]) => apply(line, blockEdit(line, before, after, b));
		expect(at('', null, null, 'code')).toBe('```\n‹›\n```\n');
		expect(at('', 'words', 'more', 'code')).toBe('\n```\n‹›\n```\n');
		expect(at('', 'words', '', 'code')).toBe('\n```\n‹›\n```');
		expect(at('words', null, null, 'rule')).toBe('words\n\n---\n‹›');
		expect(at('x = 1', null, null, 'code')).toBe('```\n‹x = 1›\n```\n');
		expect(at('- [ ] ', '- [ ] one', null, 'code')).toBe('\n```\n‹›\n```\n');
	});
});
