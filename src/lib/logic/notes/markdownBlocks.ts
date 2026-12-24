import { taskRefOf } from './noteTaskRefs';
import { opaqueRanges, referenceKey, webAddress, type References, NO_REFERENCES } from './markdownInline';
import { imageLineRe, pictureWidth, unescapeCaption } from './noteImages';
import { indentWidth, pictureLevel } from './pictureIndent';

/*
 * The Markdown notes understand, line by line (logic/notes/MarkdownBlocks.kt): CommonMark's, and nothing past it but
 * what a list of things to do needs. # headings, - or + list, 1. or 1) list, - [ ] to-do, > quote, --- rule, ``` code
 * blocks, pictures. What other apps add to it (tables, formulas, diagrams, callouts, highlights…) is text as it is
 * written. Each block keeps the number of its line, which a click on a to-do changes.
 * Pallino's Markdown takes no HTML (docs/MARKDOWN.md): what is drawn is DOM nodes made from these blocks, never HTML.
 */

export type BlockKind =
	| 'H1'
	| 'H2'
	| 'H3'
	| 'Todo'
	| 'Bullet'
	| 'Numbered'
	| 'Quote'
	| 'Paragraph'
	| 'Code'
	| 'Rule'
	| 'Image'
	| 'Task';

/**
 * [marker] is the number of a numbered item or a code block's language; [level] how far a list item is under the
 * ones above (0 to 3), or how deep a quote is; [line] where the block starts.
 */
export interface Block {
	kind: BlockKind;
	text: string;
	line: number;
	done?: boolean;
	marker?: string;
	level?: number;
	/** A quote right under another one deeper or less deep: their line goes on. */
	joined?: boolean;
	imageWidth?: number;
	/** A task (noteTaskRefs.ts, kind Task): its id; [text] the title its line keeps. Whether it is done is the task's. */
	task?: string;
}

export const todoLineRe = /^\s*[-*+] \[( |x|X)\]\s?(.*)$/u;
export const headingLineRe = /^ {0,3}(#{1,6})\s+(.*)$/u;
export const bulletLineRe = /^\s*[-*+]\s+(.*)$/u;
export const numberedLineRe = /^\s*(\d+)([.)])\s+(.*)$/u;
/** ---, *** or ___ alone on a line (spaces between are fine). */
export const ruleLineRe = /^ {0,3}([-*_])(?:[ \t]*\1){2,}[ \t]*$/u;
/** ">" once or more: a quote, one step deeper for each. */
export const quoteLineRe = /^ {0,3}((?:>[ \t]?)+)(.*)$/u;
export const headingEndRe = /(?:^|[ \t]+)#+[ \t]*$/u;

/** A heading's words, without the "#"s that can close it: "## Title ##". */
export function headingWords(words: string): string {
	return words.replace(headingEndRe, '');
}

/** One level of nesting: a list item with two spaces (or a tab) before it is under the item above. */
export function listLevel(line: string): number {
	const indent = /^[ \t]*/.exec(line)![0];
	return indent.includes('\t') || indent.length >= 2 ? 1 : 0;
}

/** A block between two fences: the lines of the fences, its language, the fence's indent. */
export interface Fence {
	open: number;
	close: number;
	info: string;
	indent: number;
}

const fenceOpenRe = /^([ \t]*)(`{3,}|~{3,})[ \t]*([^\s`]*)[^`]*$/u;

/**
 * The code blocks of [lines]: from a fence to the next one of the same mark, at least as long. A fence
 * that isn't closed opens nothing (with [openEnded], it runs to the end: while the block is being written).
 */
export function fencesIn(lines: string[], openEnded = false): Fence[] {
	const out: Fence[] = [];
	let i = 0;
	while (i < lines.length) {
		const open = fenceOpenRe.exec(lines[i]);
		if (!open) {
			i++;
			continue;
		}
		const mark = open[2];
		const closeRe = new RegExp('^[ \\t]*' + (mark[0] === '`' ? '`' : '~') + '{' + mark.length + ',}[ \\t]*$', 'u');
		let close = -1;
		for (let k = i + 1; k < lines.length; k++) if (closeRe.test(lines[k])) {
			close = k;
			break;
		}
		if (close >= 0) {
			out.push({ open: i, close, info: open[3], indent: open[1].length });
			i = close + 1;
		} else if (openEnded) {
			out.push({ open: i, close: lines.length, info: open[3], indent: open[1].length });
			i = lines.length;
		} else i++;
	}
	return out;
}

/** The lines of code blocks, their fences too: what reads to-dos, headings and tasks leaves them alone. */
export function fencedLines(text: string, openEnded = false): Set<number> {
	const lines = text.split('\n');
	const out = new Set<number>();
	for (const f of fencesIn(lines, openEnded)) for (let i = f.open; i <= Math.min(f.close, lines.length - 1); i++) out.add(i);
	return out;
}

/**
 * The line that closes the code block [text] ends in, or null when it ends in none: a card is read from the start of a
 * note, and a code block the cut goes through is one there too (NotePreviewSource.kt).
 */
export function closingFence(text: string): string | null {
	const lines = text.split('\n');
	const last = fencesIn(lines, true).at(-1);
	return last && last.close === lines.length ? fenceOpenRe.exec(lines[last.open])![2] : null;
}

/** "[id]: https://… "title"": what "[words][id]" opens. Unrolled, so it stays linear without possessive quantifiers. */
const linkDefRe = /^ {0,3}\[((?:\\.|[^\]\\^])[^\]\\]*(?:\\.[^\]\\]*)*)\]:[ \t]*(<[^<>\n]+>|\S+)(?:[ \t]+(?:"[^"]*"|'[^']*'|\([^)]*\)))?[ \t]*$/u;

/** Whether [line] says what "[words][id]" opens: such a line isn't shown. */
export function isLinkDefinition(line: string): boolean {
	if (!line.includes(']:')) return false;
	const m = linkDefRe.exec(line);
	return m != null && webAddress(m[2]) != null;
}

/** The links [text] defines ("[id]: https://…"), outside its code blocks; written twice, the first one counts. */
export function noteReferences(text: string): References {
	if (!text.includes(']:')) return NO_REFERENCES;
	const lines = text.split('\n');
	const code = fencedLines(text);
	const links = new Map<string, string>();
	lines.forEach((l, i) => {
		if (code.has(i) || !l.includes(']:')) return;
		const def = linkDefRe.exec(l);
		if (def && webAddress(def[2]) != null) {
			const key = referenceKey(def[1]);
			if (!links.has(key)) links.set(key, def[2].replace(/^<|>$/g, ''));
		}
	});
	return links.size === 0 ? NO_REFERENCES : { links };
}

/**
 * The lines of code blocks, link definitions and tables ("| a | b |", drawn elsewhere): a merge keeps them whole, and no
 * task is looked for in them.
 */
export function structuredLines(text: string): Set<number> {
	const out = fencedLines(text);
	text.split('\n').forEach((l, i) => {
		if (l.trimStart().startsWith('|') || isLinkDefinition(l)) out.add(i);
	});
	return out;
}

// ---------- comments ----------

/**
 * [body] without its Markdown comments ("<!-- … -->"), each line still where it was. In code "<!--" is what it
 * is written. Linear: a line with 5,000 comments is read once.
 */
export function withoutMarkdownComments(body: string): string {
	if (!body.includes('<!--')) return body;
	const lines = body.split('\n');
	const fenced = fencesIn(lines);
	const search = fenced.length === 0 ? body : lines.map((l, i) => (fenced.some((f) => i >= f.open && i <= f.close) ? ' '.repeat(l.length) : l)).join('\n');
	const opaque = new Map<number, [number, number][]>();
	const isOpaqueAt = (at: number) => {
		const start = search.lastIndexOf('\n', at) + 1;
		let ranges = opaque.get(start);
		if (!ranges) {
			const endNl = search.indexOf('\n', at);
			ranges = opaqueRanges(search.slice(start, endNl < 0 ? search.length : endNl));
			opaque.set(start, ranges);
		}
		const x = at - start;
		// ranges are in order: a binary search
		let lo = 0;
		let hi = ranges.length - 1;
		while (lo <= hi) {
			const mid = (lo + hi) >> 1;
			if (x < ranges[mid][0]) hi = mid - 1;
			else if (x >= ranges[mid][1]) lo = mid + 1;
			else return true;
		}
		return false;
	};
	let out = '';
	let kept = 0;
	let from = 0;
	for (;;) {
		const open = search.indexOf('<!--', from);
		const close = open < 0 ? -1 : search.indexOf('-->', open + 4);
		if (close < 0) break;
		from = open + 4;
		if (isOpaqueAt(open)) continue;
		out += body.slice(kept, open);
		const gone = body.slice(open, close);
		for (let k = 0; k < gone.length; k++) if (gone[k] === '\n') out += '\n';
		from = close + 3;
		kept = out.endsWith(' ') && body[from] === ' ' ? from + 1 : from;
	}
	return out + body.slice(kept);
}

// ---------- blocks ----------

function lineBlock(l: string, i: number): Block | null {
	if (l.trim() === '') return null;
	const h = headingLineRe.exec(l);
	if (h) {
		const depth = h[1].length;
		return { kind: depth === 1 ? 'H1' : depth === 2 ? 'H2' : 'H3', text: headingWords(h[2]), line: i, level: Math.max(0, depth - 3) };
	}
	if (l.length < 2000 && ruleLineRe.test(l)) return { kind: 'Rule', text: '', line: i };
	// a task: a block of its own, never in a list
	const ref = l.length < 2000 ? taskRefOf(l, i) : null;
	if (ref) return { kind: 'Task', text: ref.title, line: i, task: ref.id };
	const todo = todoLineRe.exec(l);
	if (todo) return { kind: 'Todo', text: todo[2], line: i, done: todo[1].toLowerCase() === 'x', level: listLevel(l) };
	const b = bulletLineRe.exec(l);
	if (b) return { kind: 'Bullet', text: b[1], line: i, level: listLevel(l) };
	const num = numberedLineRe.exec(l);
	if (num) return { kind: 'Numbered', text: num[3], line: i, marker: num[1] + num[2], level: listLevel(l) };
	const q = l.length < 20000 ? quoteLineRe.exec(l) : null;
	if (q) return { kind: 'Quote', text: q[2], line: i, level: (q[1].match(/>/g)?.length ?? 1) - 1 };
	// a picture of the note alone on its line: its words are the caption, its path the marker ("img/…")
	const img = l.length < 2000 && l.includes('](img/') ? imageLineRe.exec(l) : null;
	if (img) return { kind: 'Image', text: unescapeCaption(img[1]), line: i, marker: img[2] };
	return { kind: 'Paragraph', text: l, line: i };
}

const LIST_KINDS = new Set<BlockKind>(['Todo', 'Bullet', 'Numbered']);
/** How far in a list item can go in a text note's preview. */
export const MAX_LEVEL = 3;

/** Each list item as far in as its indent puts it under the items above, up to [MAX_LEVEL]; a picture under one too. */
function nested(blocks: Block[], lines: string[]): Block[] {
	const indents: number[] = [];
	return blocks.map((b) => {
		// a picture under an item leaves the list open: the next item goes on with it
		const far = b.kind === 'Image' ? indentWidth(lines[b.line]) : 0;
		if (far > 0) return { ...b, level: pictureLevel(indents, far) };
		if (!LIST_KINDS.has(b.kind)) {
			indents.length = 0;
			return b;
		}
		const w = indentWidth(lines[b.line]);
		while (indents.length > 0 && indents[indents.length - 1] > w) indents.pop();
		if (indents.length === 0 || indents[indents.length - 1] < w) indents.push(w);
		return { ...b, level: Math.min(indents.length - 1, MAX_LEVEL) };
	});
}

/**
 * The lines of a quote, one after the other at the same depth, in one block. A line of text right under a quote is part
 * of it, as in any Markdown.
 */
function quotes(blocks: Block[]): Block[] {
	const out: Block[] = [];
	let lastLine = -2;
	for (const b of blocks) {
		const prev = out[out.length - 1];
		const next = b.line === lastLine + 1 && prev?.kind === 'Quote';
		if (next && ((b.kind === 'Quote' && prev.level === b.level) || b.kind === 'Paragraph')) out[out.length - 1] = { ...prev, text: prev.text + '\n' + b.text };
		else out.push(next && b.kind === 'Quote' ? { ...b, joined: true } : b);
		lastLine = b.line;
	}
	return out;
}

function outdent(line: string, indent: number): string {
	const own = /^[ \t]*/.exec(line)![0].length;
	return line.slice(Math.min(indent, own));
}

/** The blocks of a note's text, each with the number of its line. */
export function parseBlocks(body: string): Block[] {
	const raw = body.split('\n');
	const lines = withoutMarkdownComments(body).split('\n');
	const fences = new Map<number, Fence>();
	for (const f of fencesIn(raw)) fences.set(f.open, f);
	const out: Block[] = [];
	let i = 0;
	while (i < lines.length) {
		const fence = fences.get(i);
		if (fence) {
			const text = raw.slice(fence.open + 1, fence.close).map((l) => outdent(l, fence.indent)).join('\n');
			out.push({ kind: 'Code', text, line: fence.open, marker: fence.info });
			i = fence.close + 1;
			continue;
		}
		// what "[words][id]" opens isn't shown
		if (isLinkDefinition(lines[i])) {
			i++;
			continue;
		}
		const b = lineBlock(lines[i], i);
		// Comments have already been stripped for display. Only an actual picture can carry a width.
		if (b?.kind === 'Image' && raw[i] !== lines[i]) {
			const width = imageLineRe.exec(raw[i])?.[3];
			if (width) b.imageWidth = pictureWidth(Number(width));
		}
		if (b) out.push(b);
		i++;
	}
	return quotes(nested(out, raw));
}

// ---------- prose ----------

/**
 * [text] with what isn't prose blanked out: code blocks, links, web addresses, `code` and escaped marks.
 * Spaces take their place, so lines and positions stay. A "#" or "&" in there isn't a #tag or an &project.
 */
export function proseOnly(text: string): string {
	return proseLines(text).join('\n');
}

/** Tags and projects need only the lines with their marker. Fences and link definitions still span the whole note. */
export function proseLines(text: string, marker?: '#' | '&'): string[] {
	if (marker && !text.includes(marker)) return [];
	const lines = text.split('\n');
	const fences = fencesIn(lines);
	const refs = noteReferences(text);
	const out: string[] = [];
	let fence = 0;
	for (let i = 0; i < lines.length; i++) {
		const line = lines[i];
		if (marker && !line.includes(marker)) continue;
		while (fence < fences.length && fences[fence].close < i) fence++;
		if ((fence < fences.length && fences[fence].open <= i) || isLinkDefinition(line)) {
			if (!marker) out.push(' '.repeat(line.length));
			continue;
		}
		const ranges = /[\\`[<hHwW*_]/.test(line) ? opaqueRanges(line, refs) : [];
		if (ranges.length === 0) {
			out.push(line);
			continue;
		}
		const chars = line.split('');
		for (const [a, b] of ranges) for (let k = a; k < b; k++) chars[k] = ' ';
		out.push(chars.join(''));
	}
	return out;
}

/** [text] with each match of [regex] (global) in its prose given by [transform]. */
export function replaceInProse(text: string, regex: RegExp, transform: (match: string) => string): string {
	const prose = proseOnly(text);
	const g = regex.flags.includes('g') ? regex : new RegExp(regex.source, regex.flags + 'g');
	let out = '';
	let last = 0;
	for (const m of prose.matchAll(g)) {
		const start = m.index!;
		const end = start + m[0].length;
		out += text.slice(last, start) + transform(text.slice(start, end));
		last = end;
	}
	return out + text.slice(last);
}
