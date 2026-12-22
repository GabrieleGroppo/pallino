import { describe, expect, it } from 'vitest';
import { blockLines, blockEmbed, keepsBlocks, liveBlocks, liveLine, tableOf } from './liveMarkdown';
import { noteReferences } from './markdownBlocks';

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
		// in a quote they are words, with their styles; in a callout they are what they are
		for (const words of ['- item', '# title', '- [ ] to do']) expect(liveLine(`> ${words}`)).toMatchObject({ look: 'quote', bullet: null, todo: null, marks: [] });
		expect(liveLine('> a **b**').spans.map((s) => s.look)).toContain('bold');
		expect(liveLine('> - item', undefined, 0, true).bullet).toBe(2);
		expect(liveLine('> > - item', undefined, 0, true).bullet).toBeNull();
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

	it('says what a block holds, and its language', () => {
		const text = 'before\n```js\nx()\n```\nafter';
		const e = embed(text);
		expect(e).toMatchObject({ kind: 'code', source: 'x()', info: 'js' });
	});

	it('reads a table and how its columns line up', () => {
		expect(tableOf('| a | b |\n| :-: | --: |\n| x | y |')).toEqual({ header: ['a', 'b'], aligns: ['Center', 'End'], rows: [['x', 'y']] });
	});
});

describe('the lines of blocks', () => {
	it('are those of code, tables, formulas, pictures and rules', () => {
		const lines = ['words', '```', 'x', '```', '- item', '| a | b |', '| --- | --- |', '', '$$', 'x', '$$', '---', `![](img/${'a'.repeat(64)}.webp)`, '> quote'];
		expect([...blockLines(lines)].sort((a, b) => a - b)).toEqual([1, 2, 3, 5, 6, 8, 9, 10, 11, 12]);
	});
});

describe('a key that leaves the blocks as they are', () => {
	it('is told from the line alone, and the whole note read again says the same', () => {
		let seed = 11;
		const random = (n: number) => (seed = (seed * 48271) % 2147483647) % n;
		const LINES = ['', 'words', '- item', '> quote', '| a | b |', '| --- | :-: |', '| 1 | 2 |', 'a | b', '--- | ---', '---', '```', '```js', '~~~', '$$', '$$ x $$', '$$ x', '[a]: https://a.b', 'see [a]', '`c`', '  ```', '> ```'];
		const KEYS = ['a', ' ', '|', '`', '``', '```', '~', '$', '$$', '-', ':', ']', ']:', '>', '\\'];
		let kept = 0;
		for (let round = 0; round < 6000; round++) {
			const lines = Array.from({ length: 2 + random(9) }, () => LINES[random(LINES.length)]);
			const blocks = liveBlocks(lines);
			const n = random(lines.length);
			const before = lines[n];
			const from = random(before.length + 1);
			const after = before.slice(0, from) + (random(3) === 0 ? '' : KEYS[random(KEYS.length)]) + before.slice(Math.min(before.length, from + random(3)));
			const table = blocks.find((b) => b.from <= n && n <= b.to);
			if (!keepsBlocks(before, after, table?.kind === 'table' && n > table.from + 1)) continue;
			if (before !== after) kept++;
			const next = lines.map((l, i) => (i === n ? after : l));
			const where = `${JSON.stringify(lines)}, line ${n} to ${JSON.stringify(after)}`;
			expect(liveBlocks(next), where).toEqual(blocks);
			expect(noteReferences(next.join('\n')), where).toEqual(noteReferences(lines.join('\n')));
		}
		expect(kept).toBeGreaterThan(1000);
	});
});
