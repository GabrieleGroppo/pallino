import { createHash } from 'node:crypto';
import { readFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import type { NoteHeader } from '$lib/data/notes/Note';
import { DIAGRAM_MAX_CHARS, diagramFits, diagramKind, diagramSources, ENGINE_SHA256, isDiagram } from './diagrams';
import { hexOf, lightness, mix, palette, PRINT_LOOK, themeOf } from './diagramTheme';
import { parseBlocks } from './markdownBlocks';
import { noteStats, noteTags } from './NoteLanguage';
import { cardPreview, drawBlock, parseNote, referencesOf } from './preview';

/* The cases of DiagramsTest.kt: which code blocks are diagrams, and what the rest of the app makes of their text. */

const only = (text: string) => {
	const blocks = parseBlocks(text);
	expect(blocks).toHaveLength(1);
	return blocks[0];
};

describe('diagrams', () => {
	it('are the mermaid code blocks, in any case', () => {
		const d = only('```mermaid\nflowchart TD\n  A --> B\n```');
		expect(isDiagram(d)).toBe(true);
		expect(d.text).toBe('flowchart TD\n  A --> B');
		expect(isDiagram(only('~~~Mermaid\npie\n~~~'))).toBe(true);
		expect(isDiagram(only('````MERMAID title\nsequenceDiagram\n````'))).toBe(true);
	});

	it("aren't other code, formulas, or a fence not closed", () => {
		expect(isDiagram(only('```kotlin\nval a = 1\n```'))).toBe(false);
		expect(isDiagram(only('```\nflowchart TD\n```'))).toBe(false);
		expect(isDiagram(only('```mermaidx\ngraph\n```'))).toBe(false);
		expect(isDiagram(only('$$\nx^2\n$$'))).toBe(false);
		// while it is being written it is text, as any code block
		expect(parseBlocks('```mermaid\nflowchart TD').some(isDiagram)).toBe(false);
	});

	it('hold neither tags nor to-dos', () => {
		const note = 'Plan #work\n```mermaid\nflowchart TD\n  A[#idea] --> B[- [ ] done?]\n- [ ] C\n```';
		expect(noteTags(note)).toEqual(['work']);
		expect(noteStats(note).todos).toBe(0);
		expect(parseBlocks(note).map((b) => b.kind)).toEqual(['Paragraph', 'Code']);
	});

	it('to draw are each once, and not too long', () => {
		const flow = 'flowchart TD\n  A --> B';
		const long = 'graph TD\n' + 'A-->B\n'.repeat(DIAGRAM_MAX_CHARS / 6 + 1);
		const body = '```mermaid\n' + flow + '\n```\ntext\n```mermaid\n' + flow + '\n```\n```mermaid\n' + long + '\n```\n```mermaid\n```\n```js\nx\n```';
		const sources = (text: string) => {
			const note = parseNote(text);
			return diagramSources(note.blocks.map((b) => drawBlock(b, referencesOf(note))));
		};
		expect(sources(body)).toEqual([flow]);
		expect(sources('no diagrams here')).toEqual([]);
		expect(diagramFits(' \n ')).toBe(false);
		expect(diagramFits(flow)).toBe(true);
	});

	it('are of the kind of their first word, after front matter and comments', () => {
		expect(diagramKind('flowchart LR\n A-->B')).toBe('flowchart');
		expect(diagramKind('%% who talks\n\nsequenceDiagram\n Alice->>Bob: hi')).toBe('sequenceDiagram');
		expect(diagramKind('---\ntitle: Pets\n---\npie title Pets')).toBe('pie');
		expect(diagramKind('erDiagram\n CUSTOMER ||--o{ ORDER : places')).toBe('erDiagram');
		expect(diagramKind(' \n%% nothing')).toBe('diagram');
	});

	it("are drawn by the phone's engine: the file docs/DIAGRAMS.md of the Android app names", () => {
		const sha256 = createHash('sha256').update(readFileSync('static/diagrams/mermaid-11.17.2.min.js')).digest();
		expect(sha256.toString('hex')).toBe('581ed7d74bd9048d0e3a91363927d72ef22942d7722546b27f7cc29e35390eb8');
		// and the one the policy lets run
		expect(ENGINE_SHA256).toBe(`sha256-${sha256.toString('base64')}`);
		expect(readFileSync('svelte.config.js', 'utf8')).toContain(`'${ENGINE_SHA256}'`);
	});
});

describe("a card's diagram", () => {
	// a header carries the first 701 characters of its note
	const card = (body: string) => cardPreview({ id: 'n', title: 'N', type: 'note', tags: [], preview: body.slice(0, 701) } as unknown as NoteHeader).blocks;

	it('is one to draw when the start of the note has it whole', () => {
		const blocks = card('Plan\n```mermaid\npie\n"a": 1\n```\n' + 'after\n'.repeat(200));
		expect(blocks.slice(0, 3).map((b) => b.kind)).toEqual(['Paragraph', 'Code', 'Paragraph']);
		expect(isDiagram(blocks[1])).toBe(true);
	});

	it('cut by the end of the start is code, not lines of text, and not half a diagram', () => {
		const blocks = card('Plan\n```mermaid\nflowchart TD\n' + 'A --> B\n'.repeat(200) + '```');
		expect(blocks.map((b) => b.kind)).toEqual(['Paragraph', 'Code']);
		expect(isDiagram(blocks[1])).toBe(false);
		expect(blocks[1].raw).toMatch(/^flowchart TD\nA --> B\n/);
	});

	it('in a short note that never closes it stays text', () => {
		expect(card('```mermaid\nflowchart TD').map((b) => b.kind)).toEqual(['Paragraph', 'Paragraph']);
	});
});

describe('the colours of a diagram', () => {
	it('are read as the browser computes them', () => {
		expect(hexOf('rgb(47, 95, 208)')).toBe('#2f5fd0');
		expect(hexOf('rgba(255, 255, 255, 0.5)')).toBe('#ffffff');
		expect(hexOf('color(srgb 0.2 0.4 1)')).toBe('#3366ff');
		expect(hexOf('color(srgb 1e-7 0 0.5 / 0.9)')).toBe('#000080');
		expect(hexOf('transparent')).toBeNull();
	});

	it('are mixed and measured', () => {
		expect(mix('#000000', '#ffffff', 0.5)).toBe('#808080');
		expect(mix('#112233', '#ffffff', 0)).toBe('#112233');
		expect(lightness('#ffffff')).toBeCloseTo(1);
		expect(lightness('#2f5fd0')).toBeLessThan(0.5);
	});

	it('are twelve for what is told apart, from the accent: light on light paper, dark on dark', () => {
		expect(palette('#2f5fd0', false)).toHaveLength(12);
		expect(palette('#2f5fd0', false)[0]).toBe('hsl(222, 42%, 70%)');
		expect(palette('#2f5fd0', true)[0]).toBe('hsl(222, 42%, 38%)');
		expect(new Set(palette('#ffffff', true)).size).toBe(12);
	});

	it("are the page's in Mermaid's theme", () => {
		const page = themeOf({ ink: '#ffffff', fill: '#274eab', paper: '#2f5fd0', accent: '#ffffff' });
		expect(page).toMatchObject({ darkMode: true, textColor: '#ffffff', mainBkg: '#274eab', background: '#2f5fd0' });
		expect(themeOf(PRINT_LOOK)).toMatchObject({ darkMode: false, textColor: '#111111', background: '#ffffff' });
	});
});
