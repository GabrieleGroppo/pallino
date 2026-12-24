import { describe, expect, it } from 'vitest';
import { parseBlocks, proseOnly, withoutMarkdownComments } from './markdownBlocks';
import { drawnNote } from './preview';
import { inlineSegments, inlinePlainText } from './markdownInline';
import { autoTitle, noteStats, noteTags, noteTitleFrom, titleFollowingText, toggleTodoLine } from './NoteLanguage';

const styles = (s: string) =>
	inlineSegments(s)
		.filter((x) => x.bold || x.italic || x.code || x.tag || x.link)
		.map((x) => ({ text: x.text, ...Object.fromEntries(Object.entries(x).filter(([k, v]) => k !== 'text' && v)) }));

describe('inline Markdown', () => {
	it('reads the styles', () => {
		expect(styles('**bold** and *italic*')).toEqual([
			{ text: 'bold', bold: true },
			{ text: 'italic', italic: true }
		]);
		expect(styles('***both***')).toEqual([{ text: 'both', bold: true, italic: true }]);
		expect(styles('_slanted_ __bold__ ___both___')).toEqual([
			{ text: 'slanted', italic: true },
			{ text: 'bold', bold: true },
			{ text: 'both', bold: true, italic: true }
		]);
		expect(styles('`x = 1`')).toEqual([{ text: 'x = 1', code: true }]);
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
		// what other apps add is text, as it is written
		for (const s of ['~~gone~~', '==mark==', '$x^2$', 'text[^1]', '| a | b |']) {
			expect(styles(s), s).toEqual([]);
			expect(inlinePlainText(s)).toBe(s);
		}
	});

	it('reads links, addresses and tags', () => {
		expect(styles('[docs](https://example.org "x")')).toEqual([{ text: 'docs', link: 'https://example.org' }]);
		expect(styles('see www.example.org.')).toEqual([{ text: 'www.example.org', link: 'https://www.example.org' }]);
		expect(styles('<mail@example.org>')).toEqual([{ text: 'mail@example.org', link: 'mailto:mail@example.org' }]);
		expect(styles('#thesis and [a #b](https://x.org)')).toEqual([
			{ text: '#thesis', tag: true },
			// a link's words keep their pieces, none of them a tag
			{ text: 'a ', link: 'https://x.org' },
			{ text: '#b', link: 'https://x.org' }
		]);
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
			'H1', 'H2', 'Bullet', 'Bullet', 'Numbered', 'Todo', 'Todo', 'Quote', 'Rule', 'Code', 'Paragraph', 'Paragraph', 'Paragraph', 'Paragraph', 'Paragraph'
		]);
		expect(blocks[3].level).toBe(1);
		expect(blocks[6].done).toBe(true);
		// a callout, a table and a footnote are their text, line by line
		expect(blocks[7].text).toBe('quote\n[!TIP] Bring water\ninside');
		expect(blocks[9].marker).toBe('kotlin');
		expect(blocks.slice(10).map((b) => b.text)).toEqual(['| A | B |', '|---|--:|', '| 1 | 2 |', 'text[^1]', '[^1]: a note']);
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

	it('names a note after its text as it is written, unless the name is its own', () => {
		const written = (title: string, was: string, body: string) => titleFollowingText({ title, body: was }, { title, body });
		// taken from the text, it goes with it
		expect(written('Plan', '# Plan\nx', '# Plan B\nx')).toBe('Plan B');
		expect(written('milk', 'milk', '# Shopping\nmilk')).toBe('Shopping');
		expect(written('Plan', '# Plan', '')).toBe('New note');
		expect(written('New note', '', 'Call Marco')).toBe('Call Marco');
		// given on the phone, or the date of a day's note, it stays
		expect(written('My name', '# Plan\nx', '# Plan B\nx')).toBe('My name');
		expect(written('2026-11-04', '', '# Morning\nx')).toBe('2026-11-04');
		expect(written('2026-11-04', '# Morning\nx', '# Evening\nx')).toBe('2026-11-04');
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

it('draws every word of what other apps write: nothing is lost on the page', () => {
	const body = ['| a | b |', '| --- | :-: |', '| 1 | 2 |', '', '$$', 'x^2', '$$', '', '> [!WARNING]- Mind', '> the ==step==', '', 'a) ~~one~~[^1]', '', '[^1]: note'].join('\n');
	const words = drawnNote(body).flatMap((b) => (b.lines ?? [b.segs]).map((l) => (b.raw ?? '') + l.map((x) => x.text).join('')));
	expect(words).toEqual(body.split('\n').filter((l) => l !== '').map((l) => l.replace(/^> /, '')));
});
