import { describe, expect, it } from 'vitest';
import { parseBlocks, proseOnly, withoutMarkdownComments } from './markdownBlocks';
import { inlineSegments, inlinePlainText } from './markdownInline';
import { autoTitle, followedH1, leadingH1Title, noteStats, noteTags, noteTitleFrom, toggleTodoLine } from './NoteLanguage';

const styles = (s: string) =>
	inlineSegments(s)
		.filter((x) => x.bold || x.italic || x.underline || x.strike || x.highlight || x.code || x.tag || x.link || x.math)
		.map((x) => ({ text: x.text, ...Object.fromEntries(Object.entries(x).filter(([k, v]) => k !== 'text' && v)) }));

describe('inline Markdown', () => {
	it('reads the styles', () => {
		expect(styles('**bold** and *italic*')).toEqual([
			{ text: 'bold', bold: true },
			{ text: 'italic', italic: true }
		]);
		expect(styles('***both***')).toEqual([{ text: 'both', bold: true, italic: true }]);
		expect(styles('_under_ __bold__ ___both___')).toEqual([
			{ text: 'under', underline: true },
			{ text: 'bold', bold: true },
			{ text: 'both', bold: true, underline: true }
		]);
		expect(styles('~~gone~~ ==mark== `x = 1`')).toEqual([
			{ text: 'gone', strike: true },
			{ text: 'mark', highlight: true },
			{ text: 'x = 1', code: true }
		]);
		expect(styles('**a *b* c**')).toEqual([
			{ text: 'a ', bold: true },
			{ text: 'b', bold: true, italic: true },
			{ text: ' c', bold: true }
		]);
	});

	it("leaves what isn't a style", () => {
		expect(styles('2*3*4')).toEqual([]);
		expect(styles('snake_case_name')).toEqual([]);
		expect(styles('a == 1 and b == 2')).toEqual([]);
		expect(styles('from $5 to $10')).toEqual([]);
		expect(styles('C# and a/#b')).toEqual([]);
		expect(inlinePlainText('\\*not italic\\*')).toBe('*not italic*');
	});

	it('reads links, addresses, tags and formulas', () => {
		expect(styles('[docs](https://example.org "x")')).toEqual([{ text: 'docs', link: 'https://example.org' }]);
		expect(styles('see www.example.org.')).toEqual([{ text: 'www.example.org', link: 'https://www.example.org' }]);
		expect(styles('<mail@example.org>')).toEqual([{ text: 'mail@example.org', link: 'mailto:mail@example.org' }]);
		expect(styles('#thesis and [a #b](https://x.org)')).toEqual([
			{ text: '#thesis', tag: true },
			// a link's words keep their pieces, none of them a tag
			{ text: 'a ', link: 'https://x.org' },
			{ text: '#b', link: 'https://x.org' }
		]);
		expect(styles('$x^2$')).toEqual([{ text: 'x^2', math: true }]);
	});
});

describe('blocks', () => {
	it('reads every kind', () => {
		const body = [
			'# Title',
			'## Sub',
			'- item',
			'  - nested',
			'1. one',
			'- [ ] todo',
			'- [x] done',
			'> quote',
			'> [!TIP] Bring water',
			'> inside',
			'---',
			'```kotlin',
			'val x = 1',
			'```',
			'| A | B |',
			'|---|--:|',
			'| 1 | 2 |',
			'text[^1]',
			'[^1]: a note'
		].join('\n');
		const blocks = parseBlocks(body);
		expect(blocks.map((b) => b.kind)).toEqual([
			'H1', 'H2', 'Bullet', 'Bullet', 'Numbered', 'Todo', 'Todo', 'Quote', 'Quote', 'Rule', 'Code', 'Table', 'Paragraph', 'Paragraph'
		]);
		expect(blocks[3].level).toBe(1);
		expect(blocks[6].done).toBe(true);
		expect(blocks[8].callout).toEqual({ kind: 'TIP', title: 'Bring water', fold: null });
		expect(blocks[10].marker).toBe('kotlin');
		expect(blocks[11].table?.aligns).toEqual(['Start', 'End']);
		// footnotes are words, as on the phone: "[^1]: a note" is a paragraph, "text[^1]" keeps its mark
		expect(blocks[13].text).toBe('[^1]: a note');
		expect(blocks[12].text).toBe('text[^1]');
	});

	it('leaves an open fence as text', () => {
		expect(parseBlocks('```\n- [ ] still a todo').map((b) => b.kind)).toEqual(['Paragraph', 'Todo']);
	});

	it('takes comments out, line by line', () => {
		expect(withoutMarkdownComments('a <!-- b --> c\n`<!-- d -->`')).toBe('a c\n`<!-- d -->`');
	});

	it('blanks what is not prose', () => {
		expect(proseOnly('see `#x` and [#y](https://a.org) #z')).toBe('see ' + ' '.repeat(4) + ' and ' + ' '.repeat(19) + ' #z');
	});
});

describe('slow cases (docs/MARKDOWN.md) stay fast', () => {
	const cases: Record<string, string> = {
		lines: Array.from({ length: 5000 }, (_, i) => `line ${i} **bold** *it* #tag`).join('\n'),
		brackets: '['.repeat(50_000),
		bracketA: '[a'.repeat(25_000),
		bracketPairs: '[a]'.repeat(16_000),
		stars: '*'.repeat(50_000),
		unders: '_'.repeat(50_000),
		ticks: '`'.repeat(50_000),
		dollars: '$'.repeat(50_000),
		equals: '='.repeat(50_000),
		angles: '<'.repeat(50_000),
		bolds: '**a** '.repeat(8000),
		openBolds: '**a '.repeat(12_000),
		comments: '<!-- a --> '.repeat(5000),
		codeComments: '`<!-- a -->` '.repeat(5000),
		footnote: '[^1]: a\n' + '  words\n'.repeat(20_000),
		nested: Array.from({ length: 5000 }, () => '**bold *it ==hl _u ~~s~~ u_ hl== it* bold** and *x **y** z*').join('\n')
	};
	for (const [name, text] of Object.entries(cases)) {
		it(name, () => {
			const start = performance.now();
			const blocks = parseBlocks(text);
			for (const b of blocks) inlineSegments(b.text);
			noteTags(text);
			expect(performance.now() - start).toBeLessThan(2000);
		});
	}
});

describe('notes', () => {
	it('reads tags, outside code and links', () => {
		expect(noteTags('#thesis `#code` [#no](https://a.org) # Heading #Thesis #research')).toEqual(['thesis', 'research']);
	});

	it('takes a title from the text', () => {
		expect(noteTitleFrom('Some words\n# The heading')).toBe('The heading');
		expect(noteTitleFrom('A first line that is much too long to be a title')).toBe('A first line that is much…');
		expect(noteTitleFrom('')).toBe('New note');
		expect(autoTitle('- [ ] milk\n- [ ] bread')).toBe(noteTitleFrom('- [ ] milk\n- [ ] bread'));
	});

	it("takes a long note's title from its start, as a short one", () => {
		const filler = '- an item #tag\n'.repeat(500);
		expect(noteTitleFrom('Intro line\n# The heading\n' + filler)).toBe('The heading');
		expect(noteTitleFrom('```\n# not a heading\n```\n# Real one\n' + filler)).toBe('Real one');
		expect(noteTitleFrom('**bold** '.repeat(8000))).toBe('bold bold bold bold bold…');
		// what a short note gives, a long one gives
		expect(noteTitleFrom('# #only #tags\nFirst words here\n' + filler)).toBe(noteTitleFrom('# #only #tags\nFirst words here'));
		const big = '# Big\n\n' + 'Some text.\n'.repeat(20_000);
		const t0 = performance.now();
		for (let i = 0; i < 20; i++) noteTitleFrom(big + i);
		expect(performance.now() - t0).toBeLessThan(200);
	});

	it('reads a leading H1 on the first non-empty line only', () => {
		expect(leadingH1Title('# Project plan\nDetails')).toBe('Project plan');
		expect(leadingH1Title('\n  # **Bold** heading #tag\nBody')).toBe('Bold heading');
		expect(leadingH1Title('Intro line\n# Heading later')).toBeNull();
		expect(leadingH1Title('## Second level')).toBeNull();
		expect(leadingH1Title('# #only #tags')).toBeNull();
	});

	it('follows a leading H1 unless the note was renamed away from it', () => {
		// a title that was the H1, or a note that had none, follows the new H1
		expect(followedH1('Plan', '# Plan\nx', '# Plan B\nx')).toBe('Plan B');
		expect(followedH1('Groceries', 'milk', '# Shopping\nmilk')).toBe('Shopping');
		// a name chosen over the H1 stays
		expect(followedH1('My name', '# Plan\nx', '# Plan B\nx')).toBeNull();
		// no H1 now: nothing to follow
		expect(followedH1('Plan', '# Plan\nx', 'x')).toBeNull();
	});

	it('counts and toggles to-dos', () => {
		expect(noteStats('- [ ] a\n- [x] b\n```\n- [ ] c\n```')).toEqual({ todos: 2, todosOpen: 1, hasHeading: false });
		expect(toggleTodoLine('- [ ] a\n- [x] b', 0)).toBe('- [x] a\n- [x] b');
	});
});

it('indexes tags in a long note with hundreds of code blocks, inline links and definitions', () => {
	const lines = Array.from({ length: 600 }, (_, i) => [
		'~~~', '#sample' + i, '~~~', 'See [#link][ref] and `#literal` and #group' + i % 4
	]).flat();
	const body = [...lines, '[ref]: https://example.org/#ignored', '#last'].join('\n');
	expect(noteTags(body)).toEqual(['group0', 'group1', 'group2', 'group3', 'last']);
	expect(proseOnly(body)).toHaveLength(body.length);
});
