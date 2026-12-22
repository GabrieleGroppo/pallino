import { taskRefOf } from './noteTaskRefs';
import { inlinePieces, opaqueRanges, referenceKey, webAddress, type References, NO_REFERENCES } from './markdownInline';
import { imageLineRe, pictureWidth, unescapeCaption } from './noteImages';
import { indentWidth, pictureLevel } from './pictureIndent';
import { letterLineRe, letteredLines } from './letteredLists';

/*
 * The Markdown notes understand, line by line (logic/notes/MarkdownBlocks.kt and MarkdownTables.kt): # headings,
 * - or + list, 1. or 1) list, - [ ] to-do, > quote and > [!NOTE] callout, --- rule, ``` code blocks, $$ formulas,
 * | tables |. Footnotes aren't drawn (as on the phone since 10 November): "[^1]" and "[^1]: …" stay as they are
 * written. Each block keeps the number of its line, which a click on a to-do changes.
 * Pallino's Markdown takes no HTML (docs/MARKDOWN.md): the preview builds DOM nodes from these blocks, never HTML.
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
	| 'Math'
	| 'Rule'
	| 'Table'
	| 'Footnote'
	| 'Image'
	| 'Task';

export type ColumnAlign = 'Start' | 'Center' | 'End';

export interface MarkdownTable {
	header: string[];
	aligns: ColumnAlign[];
	rows: string[][];
}

/** A callout, as GitHub and Obsidian write it ("> [!TIP] Its title"); [fold] '+' open, '-' closed, null fixed. */
export interface Callout {
	kind: string;
	title: string;
	fold: '+' | '-' | null;
}

/**
 * [marker] is the number of a numbered item or a code block's language; [level] how far a list item is under the
 * ones above (0 to 3), how deep a quote is, or a footnote's number; [line] where the block starts.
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
	table?: MarkdownTable;
	callout?: Callout;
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

/** A block between two fences: the lines of the fences, its language, the fence's indent; a formula too. */
export interface Fence {
	open: number;
	close: number;
	info: string;
	indent: number;
	math: boolean;
}

const fenceOpenRe = /^([ \t]*)(`{3,}|~{3,})[ \t]*([^\s`]*)[^`]*$/u;
const mathFenceRe = /^[ \t]*\$\$[ \t]*$/u;
const mathLineRe = /^[ \t]*\$\$([^$\\]*(?:\\.[^$\\]*)*)\$\$[ \t]*$/u;

function mathFenceAt(lines: string[], i: number, openEnded: boolean): Fence | null {
	const line = lines[i];
	if (!line.includes('$$')) return null;
	const one = mathLineRe.exec(line);
	if (one && one[1].trim() !== '') return { open: i, close: i, info: '', indent: 0, math: true };
	if (!mathFenceRe.test(line)) return null;
	let close = -1;
	for (let k = i + 1; k < lines.length; k++) if (mathFenceRe.test(lines[k])) {
		close = k;
		break;
	}
	if (close < 0) return openEnded ? { open: i, close: lines.length, info: '', indent: 0, math: true } : null;
	// all that is between two "$$" is a formula, nothing yet too: its closing "$$" would open another one otherwise
	return { open: i, close, info: '', indent: 0, math: true };
}

/**
 * The code blocks and formulas of [lines]: from a fence to the next one of the same mark, at least as long. A fence
 * that isn't closed opens nothing (with [openEnded], it runs to the end: while the block is being written).
 */
export function fencesIn(lines: string[], openEnded = false): Fence[] {
	const out: Fence[] = [];
	let i = 0;
	while (i < lines.length) {
		const formula = mathFenceAt(lines, i, openEnded);
		if (formula) {
			out.push(formula);
			i = formula.close + 1;
			continue;
		}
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
			out.push({ open: i, close, info: open[3], indent: open[1].length, math: false });
			i = close + 1;
		} else if (openEnded) {
			out.push({ open: i, close: lines.length, info: open[3], indent: open[1].length, math: false });
			i = lines.length;
		} else i++;
	}
	return out;
}

/** The lines of code blocks and formulas, their fences too: what reads to-dos, headings and tasks leaves them alone. */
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
	return last && !last.math && last.close === lines.length ? fenceOpenRe.exec(lines[last.open])![2] : null;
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
	return links.size === 0 ? NO_REFERENCES : { links, footnotes: new Map() };
}

// ---------- tables ----------

const delimiterRe = /^[ \t]*\|?(?:[ \t]*:?-+:?[ \t]*\|)*[ \t]*:?-+:?[ \t]*\|?[ \t]*$/u;

function formulaRanges(s: string): [number, number][] {
	return s.includes('$') ? inlinePieces(s).filter((p) => p.kind === 'Math').map((p) => [p.start, p.end]) : [];
}

/** A cell where its row's line has it: from [start] to [end] between its "|", its words from [from] to [to]; as it reads. */
export interface TableCell {
	start: number;
	end: number;
	from: number;
	to: number;
	text: string;
}

/**
 * The cells of row [line]: what is between the "|"; "\|" is a "|" in a cell, and so is one in `code` or in a $formula$. A
 * "\`" is a "`" that opens no code (tableEdit.ts writes one left alone so, or the "|" after it would be code too).
 */
export function tableRow(line: string): TableCell[] {
	let a = line.length - line.trimStart().length;
	let b = Math.max(a, line.trimEnd().length);
	if (line[a] === '|' && a < b) a++;
	if (b > a && line[b - 1] === '|' && !(b - 1 > a && line[b - 2] === '\\')) b--;
	const cells: TableCell[] = [];
	const formulas = formulaRanges(line.slice(a, b));
	let start = a;
	let text = '';
	let code = false;
	const close = (end: number) => {
		const within = line.slice(start, end);
		const words = within.trim();
		const from = words === '' ? Math.min(start + 1, end) : start + within.indexOf(words);
		cells.push({ start, end, from, to: from + words.length, text: text.trim() });
		text = '';
	};
	for (let i = a; i < b; i++) {
		const c = line[i];
		if (formulas.some(([x, y]) => i - a >= x && i - a < y)) text += c;
		else if (c === '\\' && i + 1 < b && line[i + 1] === '|') {
			text += '|';
			i++;
		} else if (c === '\\' && !code && i + 1 < b && line[i + 1] === '`') {
			text += '\\`';
			i++;
		} else if (c === '`') {
			code = !code;
			text += c;
		} else if (c === '|' && !code) {
			close(i);
			start = i + 1;
		} else text += c;
	}
	close(b);
	return cells;
}

/** What the cells of row [line] read as. */
export const tableCells = (line: string): string[] => tableRow(line).map((c) => c.text);

const rowLike = (line: string) => line.includes('|') && line.trim() !== '';

/** The table starting at [start], with the index of its last line, or null. */
export function tableAt(lines: string[], start: number): [MarkdownTable, number] | null {
	if (start + 1 >= lines.length || !rowLike(lines[start]) || !lines[start + 1].includes('|')) return null;
	if (lines[start + 1].length > 4000 || !delimiterRe.test(lines[start + 1])) return null;
	const header = tableCells(lines[start]);
	const aligns: ColumnAlign[] = tableCells(lines[start + 1]).map((c) => {
		const left = c.startsWith(':');
		const right = c.endsWith(':');
		return left && right ? 'Center' : right ? 'End' : 'Start';
	});
	if (aligns.length !== header.length) return null;
	let end = start + 1;
	const rows: string[][] = [];
	while (end + 1 < lines.length && rowLike(lines[end + 1])) {
		end++;
		const cells = tableCells(lines[end]);
		rows.push(header.map((_, i) => cells[i] ?? ''));
	}
	return [{ header, aligns, rows }, end];
}

/** The lines of code blocks, tables and link definitions. */
export function structuredLines(text: string): Set<number> {
	const lines = text.split('\n');
	const out = fencedLines(text);
	lines.forEach((l, i) => {
		if (!out.has(i) && isLinkDefinition(l)) out.add(i);
	});
	let i = 0;
	while (i < lines.length) {
		const t = out.has(i) ? null : tableAt(lines, i);
		if (t) {
			for (let k = i; k <= t[1]; k++) out.add(k);
			i = t[1] + 1;
		} else i++;
	}
	return out;
}

// ---------- comments ----------

/**
 * [body] without its Markdown comments ("<!-- … -->"), each line still where it was. In code and formulas "<!--" is
 * what it is written. Linear: a line with 5,000 comments is read once.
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

export const calloutRe = /^\[!([\p{L}][\p{L}\p{N}_-]*)\]([+-]?)[ \t]*(.*)$/u;

/**
 * The lines of a quote, one after the other at the same depth, in one block; "[!TIP]" makes it a callout. What is quoted
 * in a callout is of the callout, with the ">" it has more.
 */
function quotes(blocks: Block[]): Block[] {
	const out: Block[] = [];
	let lastLine = -2;
	let inCallout = false;
	for (const b of blocks) {
		const prev = out[out.length - 1];
		const next = b.line === lastLine + 1 && prev?.kind === 'Quote';
		const deeper = next && inCallout && b.kind === 'Quote' ? b.level! - prev.level! : 0;
		if (deeper > 0) {
			out[out.length - 1] = { ...prev, text: `${prev.text}\n${'> '.repeat(deeper)}${b.text}` };
			lastLine = b.line;
			continue;
		}
		const opensCallout = b.kind === 'Quote' && calloutRe.test(b.text.trim());
		if (next && !opensCallout && ((b.kind === 'Quote' && prev.level === b.level) || (!inCallout && b.kind === 'Paragraph'))) {
			out[out.length - 1] = { ...prev, text: prev.text + '\n' + b.text };
		} else {
			out.push(next && !inCallout && !opensCallout && b.kind === 'Quote' ? { ...b, joined: true } : b);
			inCallout = opensCallout;
		}
		lastLine = b.line;
	}
	return out.map((b) => {
		if (b.kind !== 'Quote') return b;
		const firstLine = b.text.split('\n', 1)[0].trim();
		const m = calloutRe.exec(firstLine);
		if (!m) return b;
		const nl = b.text.indexOf('\n');
		return {
			...b,
			text: nl < 0 ? '' : b.text.slice(nl + 1),
			callout: { kind: m[1].toUpperCase(), title: m[3].trim(), fold: (m[2] || null) as '+' | '-' | null }
		};
	});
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
	const letters = letteredLines(lines);
	const out: Block[] = [];
	let i = 0;
	while (i < lines.length) {
		const fence = fences.get(i);
		if (fence) {
			const text =
				fence.open === fence.close
					? mathLineRe.exec(raw[fence.open])![1].trim()
					: raw.slice(fence.open + 1, fence.close).map((l) => outdent(l, fence.indent)).join('\n');
			// a formula with nothing in it has nothing to draw: its "$$" as they are written
			if (fence.math && text.trim() === '') for (const n of [fence.open, fence.close]) out.push({ kind: 'Paragraph', text: raw[n], line: n });
			else out.push({ kind: fence.math ? 'Math' : 'Code', text, line: fence.open, marker: fence.info });
			i = fence.close + 1;
			continue;
		}
		// what "[words][id]" opens isn't shown
		if (isLinkDefinition(lines[i])) {
			i++;
			continue;
		}
		const table = lines[i].includes('|') ? tableAt(lines, i) : null;
		if (table) {
			const [t, end] = table;
			out.push({ kind: 'Table', text: [t.header, ...t.rows].map((r) => r.join(' · ')).join('\n'), line: i, table: t });
			i = end + 1;
			continue;
		}
		const letter = letters.has(i) ? letterLineRe.exec(lines[i])! : null;
		// "a." with no space after it is words, as "1." is
		const b = letter?.[4] ? ({ kind: 'Numbered', text: letter[5], line: i, marker: letter[2] + letter[3], level: listLevel(lines[i]) } satisfies Block as Block) : lineBlock(lines[i], i);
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
 * [text] with what isn't prose blanked out: code blocks, formulas, links, web addresses, `code` and escaped marks.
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
		const ranges = /[\\`$[<hHwW*_~=#]/.test(line) ? opaqueRanges(line, refs) : [];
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
