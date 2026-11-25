import type { BlockKind } from './markdownBlocks';

/*
 * Diagrams in a note: a code block whose language is "mermaid" (```mermaid), as on GitHub, GitLab and Obsidian
 * (logic/notes/Diagrams.kt; the contract is docs/DIAGRAMS.md of the Android app). The text stays as it is written
 * (export, sync, search); the preview, the cards and the print draw it (ui/notes/diagrams.ts).
 */
export const DIAGRAM_LANGUAGE = 'mermaid';

/**
 * What the engine is (static/diagrams, Mermaid 11.17.2, the phone's file): the app's Content Security Policy
 * (svelte.config.js) and its frame's let this script run, and no other.
 */
export const ENGINE_SHA256 = 'sha256-WB7X10vZBI0OOpE2OSfXLvIpQtdyJUayf3zCnjU5Drg=';

/** Past this many characters a diagram isn't drawn, and shows as code: the same limit as Mermaid's maxTextSize. */
export const DIAGRAM_MAX_CHARS = 20_000;

/** Whether this block is a diagram to draw: a code block in [DIAGRAM_LANGUAGE], in any case ("```Mermaid"). */
export function isDiagram(b: { kind: BlockKind; marker?: string }): boolean {
	return b.kind === 'Code' && b.marker?.toLowerCase() === DIAGRAM_LANGUAGE;
}

/** Whether [source] is worth handing to the engine: something written, within [DIAGRAM_MAX_CHARS]. */
export function diagramFits(source: string): boolean {
	return source.length <= DIAGRAM_MAX_CHARS && source.trim() !== '';
}

/** The diagrams among [blocks] that can be drawn, in order and each once: what a print draws before it starts. */
export function diagramSources(blocks: { kind: BlockKind; marker?: string; raw?: string }[]): string[] {
	return [...new Set(blocks.filter(isDiagram).map((b) => b.raw ?? ''))].filter(diagramFits);
}

/**
 * What kind of diagram [source] is, from its first word ("flowchart", "sequenceDiagram", "pie"…), for what is said of
 * it to a screen reader; lines of front matter (---) and comments (%%) are skipped.
 */
export function diagramKind(source: string): string {
	let inFrontMatter = false;
	for (const raw of source.split('\n')) {
		const line = raw.trim();
		if (line === '---') {
			inFrontMatter = !inFrontMatter;
			continue;
		}
		if (inFrontMatter || line === '' || line.startsWith('%%')) continue;
		return /^[^\s:{]*/.exec(line)![0] || 'diagram';
	}
	return 'diagram';
}
