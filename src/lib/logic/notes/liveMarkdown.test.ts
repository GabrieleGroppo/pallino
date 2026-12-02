import { describe, expect, it } from 'vitest';
import { blockEmbed, formulaStarted, liveBlocks, liveLine, newFormula, removed, rewritten, tableMarkdown, tableOf } from './liveMarkdown';

/** The parts of [l] its marks are: what Live puts out of sight. */
const marksOf = (l: string) => liveLine(l).marks.map(([a, b]) => l.slice(a, b));

/** [text]'s block [i] as an embed. */
function embed(text: string, i = 0) {
	const lines = text.split('\n');
	const starts = [0];
	for (const l of lines) starts.push(starts[starts.length - 1] + l.length + 1);
	return blockEmbed(text, liveBlocks(lines)[i], (n) => starts[n], (n) => starts[n] + lines[n].length);
}

describe('Live: a line as it looks (LiveMarkdownTest)', () => {
	it('puts a heading’s marks out of sight, its closing ones too', () => {
		const l = liveLine('## Title ##');
		expect(l.look).toBe('h2');
		expect(marksOf('## Title ##')).toEqual(['## ', ' ##']);
	});

	it('styles the words between marks, inside one another', () => {
		const l = liveLine('a **bold *and* italic** ==hi==');
		expect(marksOf('a **bold *and* italic** ==hi==')).toEqual(['**', '**', '*', '*', '==', '==']);
		const looks = l.spans.map((s) => s.look);
		expect(looks).toContain('bold');
		expect(looks).toContain('italic');
		expect(looks).toContain('highlight');
	});

	it('keeps a link’s words, its address out of sight', () => {
		const text = 'see [the site](https://example.com) now';
		expect(marksOf(text)).toEqual(['[', '](https://example.com)']);
		const link = liveLine(text).spans.find((s) => s.look === 'link')!;
		expect(text.slice(link.from, link.to)).toBe('the site');
	});

	it('draws a to-do’s box, a bullet and a quote’s bar', () => {
		expect(liveLine('- [x] done').todo).toEqual({ at: 0, done: true });
		expect(liveLine('  - [ ] open').todo).toEqual({ at: 2, done: false });
		expect(liveLine('- item').bullet).toBe(0);
		expect(liveLine('> > deep').quotes).toEqual([0, 2]);
	});

	it('finds a formula in a line, and leaves a price alone', () => {
		expect(liveLine('area $\\pi r^2$ here').formulas).toEqual([{ from: 5, to: 14, latex: '\\pi r^2' }]);
		expect(liveLine('it costs $5 and $6').formulas).toEqual([]);
	});

	it('puts a rule out of sight, and makes a link definition faint', () => {
		expect(liveLine('---')).toMatchObject({ look: 'rule', marks: [[0, 3]] });
		expect(liveLine('[id]: https://example.com').spans).toEqual([{ from: 0, to: 25, look: 'faint' }]);
	});
});

describe('Live: the parts drawn whole', () => {
	it('finds code blocks, diagrams, formulas and tables, and one being written', () => {
		const text = ['```js', 'x()', '```', '| a | b |', '| - | - |', '| 1 | 2 |', '$$', 'x', '$$', '```mermaid', 'graph TD', '```', '```', 'open'].join('\n');
		expect(liveBlocks(text.split('\n')).map((b) => [b.kind, b.from, b.to, b.closed])).toEqual([
			['code', 0, 2, true],
			['table', 3, 5, true],
			['math', 6, 8, true],
			['diagram', 9, 11, true],
			['code', 12, 13, false]
		]);
	});

	it('says what a block holds, and writes it anew with its language', () => {
		const text = 'before\n```js\nx()\n```\nafter';
		const e = embed(text);
		expect(e).toMatchObject({ kind: 'code', source: 'x()', info: 'js' });
		expect(rewritten(e, text, 'y()\nz()', 'ts')).toBe('before\n```ts\ny()\nz()\n```\nafter');
		expect(removed(e, text)).toBe('before\nafter');
	});

	it('fills an empty block before its closing fence', () => {
		const text = '```\n```';
		expect(rewritten(embed(text), text, 'x()')).toBe('```\nx()\n```');
	});

	it('leaves the text alone when the block changed meanwhile', () => {
		const text = '```\nx\n```';
		const e = embed(text);
		expect(rewritten(e, '```\ny\n```', 'z')).toBe('```\ny\n```');
	});

	it('writes a table back, a "|" in a cell escaped but in code', () => {
		const t = tableOf('| a | b |\n| :-: | --: |\n| x | y |')!;
		expect(t.aligns).toEqual(['Center', 'End']);
		expect(tableMarkdown({ ...t, rows: [...t.rows, ['p|q', '`r|s`']] })).toBe('| a | b |\n| :-: | --: |\n| x | y |\n| p\\|q | `r|s` |');
	});
});

describe('Live: "$$" opens a formula (NoteEmbedsTest)', () => {
	it('alone on its line, it is a formula of its own lines; in words, one in the line', () => {
		expect(formulaStarted('a\n$', 'a\n$$', 4)).toEqual({ at: 2, alone: true });
		expect(formulaStarted('so $ ok', 'so $$ ok', 5)).toEqual({ at: 3, alone: false });
	});

	it('is not one after a dollar, an escape, in code or closing a formula', () => {
		expect(formulaStarted('$$', '$$$', 3)).toBeNull();
		expect(formulaStarted('\\$', '\\$$', 3)).toBeNull();
		expect(formulaStarted('`$', '`$$', 3)).toBeNull();
		expect(formulaStarted('$$\nx\n$', '$$\nx\n$$', 7)).toBeNull();
	});

	it('writes the formula in the place of its marks, or leaves two dollars, or takes them away', () => {
		expect(newFormula('a $$ b', 2, false, 'x^2')).toEqual({ text: 'a $x^2$ b', cursor: 7 });
		expect(newFormula('$$\nnext', 0, true, 'x')).toEqual({ text: '$$\nx\n$$\nnext', cursor: 8 });
		expect(newFormula('a $$', 2, false, ' ')).toEqual({ text: 'a \\$\\$', cursor: 6 });
		expect(newFormula('a $$', 2, false, null)).toEqual({ text: 'a ', cursor: 2 });
	});
});
