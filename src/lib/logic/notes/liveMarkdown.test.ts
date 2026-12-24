import { describe, expect, it } from 'vitest';
import { blockLines, keepsBlocks, liveBlocks, liveLine } from './liveMarkdown';
import { noteReferences } from './markdownBlocks';

/** The parts of [l] its marks are: what Live puts out of sight. */
const marksOf = (l: string) => liveLine(l).marks.map(([a, b]) => l.slice(a, b));

describe('Live: a line as it looks (LiveMarkdownTest)', () => {
	it('puts a heading’s marks out of sight, its closing ones too', () => {
		const l = liveLine('## Title ##');
		expect(l.look).toBe('h2');
		expect(marksOf('## Title ##')).toEqual(['## ', ' ##']);
	});

	it('styles the words between marks, inside one another', () => {
		const l = liveLine('a **bold *and* italic** _hi_');
		expect(marksOf('a **bold *and* italic** _hi_')).toEqual(['**', '**', '*', '*', '_', '_']);
		const looks = l.spans.map((s) => s.look);
		expect(looks).toContain('bold');
		expect(looks).toContain('italic');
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
		// in a quote they are words, with their styles
		for (const words of ['- item', '# title', '- [ ] to do']) expect(liveLine(`> ${words}`)).toMatchObject({ look: 'quote', bullet: null, todo: null, marks: [] });
		expect(liveLine('> a **b**').spans.map((s) => s.look)).toContain('bold');
	});

	it('leaves what other apps write as it is written', () => {
		for (const l of ['area $\\pi r^2$ here', '==marked== and ~~gone~~', '| a | b |', '| --- | :-: |', '$$', 'a) first', 'text[^1]'])
			expect(liveLine(l), l).toMatchObject({ look: null, marks: [], spans: [], bullet: null, todo: null, quotes: [] });
		// a callout is a quote, with the words of its first line
		expect(liveLine('> [!TIP] Bring water')).toMatchObject({ look: 'quote', quotes: [0], marks: [] });
	});

	it('puts a rule out of sight, and makes a link definition faint', () => {
		expect(liveLine('---')).toMatchObject({ look: 'rule', marks: [[0, 3]] });
		expect(liveLine('[id]: https://example.com').spans).toEqual([{ from: 0, to: 25, look: 'faint' }]);
	});
});

describe('Live: the parts drawn whole', () => {
	it('finds the code blocks, whatever their language, and one being written', () => {
		const text = ['```js', 'x()', '```', '| a | b |', '| - | - |', '| 1 | 2 |', '$$', 'x', '$$', '```mermaid', 'graph TD', '```', '```', 'open'].join('\n');
		expect(liveBlocks(text.split('\n')).map((b) => [b.info, b.from, b.to, b.closed])).toEqual([
			['js', 0, 2, true],
			['mermaid', 9, 11, true],
			['', 12, 13, false]
		]);
	});
});

describe('the lines of blocks', () => {
	it('are those of code, pictures and rules', () => {
		const lines = ['words', '```', 'x', '```', '- item', '| a | b |', '| --- | --- |', '', '$$', 'x', '$$', '---', `![](img/${'a'.repeat(64)}.webp)`, '> quote'];
		expect([...blockLines(lines)].sort((a, b) => a - b)).toEqual([1, 2, 3, 11, 12]);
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
			if (!keepsBlocks(before, after)) continue;
			if (before !== after) kept++;
			const next = lines.map((l, i) => (i === n ? after : l));
			const where = `${JSON.stringify(lines)}, line ${n} to ${JSON.stringify(after)}`;
			expect(liveBlocks(next), where).toEqual(blocks);
			expect(noteReferences(next.join('\n')), where).toEqual(noteReferences(lines.join('\n')));
		}
		expect(kept).toBeGreaterThan(1000);
	});
});
