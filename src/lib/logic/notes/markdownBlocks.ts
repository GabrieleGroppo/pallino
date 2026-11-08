import { inlinePieces, opaqueRanges, referenceKey, webAddress, type References, NO_REFERENCES } from './markdownInline';

/*
 * The Markdown notes understand, line by line (logic/notes/MarkdownBlocks.kt and MarkdownTables.kt): # headings,
 * - or + list, 1. or 1) list, - [ ] to-do, > quote and > [!NOTE] callout, --- rule, ``` code blocks, $$ formulas,
 * | tables |, [^1]: footnotes. Each block keeps the number of its line, which a click on a to-do changes.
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
	| 'Footnote';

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
	table?: MarkdownTable;
	callout?: Callout;
}

export const todoLineRe = /^\s*[-*+] \[( |x|X)\]\s?(.*)$/u;
export const headingLineRe = /^ {0,3}(#{1,6})\s+(.*)$/u;
export const bulletLineRe = /^\s*[-*+]\s+(.*)$/u;
export const numberedLineRe = /^\s*(\d+)([.)])\s+(.*)$/u;
/** ---, *** or ___ alone on a line (spaces between are fine). */
const ruleLineRe = /^ {0,3}([-*_])(?:[ \t]*\1){2,}[ \t]*$/u;
/** ">" once or more: a quote, one step deeper for each. */
export const quoteLineRe = /^ {0,3}((?:>[ \t]?)+)(.*)$/u;
const headingEndRe = /(?:^|[ \t]+)#+[ \t]*$/u;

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
interface Fence {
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
	for (let k = i + 1; k < close; k++) if (lines[k].trim() !== '') return { open: i, close, info: '', indent: 0, math: true };
	return null;
}

/**
 * The code blocks and formulas of [lines]: from a fence to the next one of the same mark, at least as long. A fence
 * that isn't closed opens nothing (with [openEnded], it runs to the end: while the block is being written).
 */
function fencesIn(lines: string[], openEnded = false): Fence[] {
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

/** "[^note]: words": a footnote. */
export const footnoteDefRe = /^ {0,3}\[\^([^\]\s]+)\]:[ \t]*(.*)$/u;
/** "[id]: https://… "title"": what "[words][id]" opens. Unrolled, so it stays linear without possessive quantifiers. */
const linkDefRe = /^ {0,3}\[((?:\\.|[^\]\\^])[^\]\\]*(?:\\.[^\]\\]*)*)\]:[ \t]*(<[^<>\n]+>|\S+)(?:[ \t]+(?:"[^"]*"|'[^']*'|\([^)]*\)))?[ \t]*$/u;

/** Whether [line] says what "[words][id]" opens: such a line isn't shown. */
export function isLinkDefinition(line: string): boolean {
	if (!line.includes(']:')) return false;
	const m = linkDefRe.exec(line);
	return m != null && webAddress(m[2]) != null;
}

/** The links and footnotes [text] defines, outside its code blocks; footnotes numbered in the order they are used. */
export function noteReferences(text: string): References {
	if (!text.includes(']:')) return NO_REFERENCES;
	const lines = text.split('\n');
	const code = fencedLines(text);
	const links = new Map<string, string>();
	const notes: string[] = [];
	lines.forEach((l, i) => {
		if (code.has(i) || !l.includes(']:')) return;
		const def = linkDefRe.exec(l);
		if (def && webAddress(def[2]) != null) {
			const key = referenceKey(def[1]);
			if (!links.has(key)) links.set(key, def[2].replace(/^<|>$/g, ''));
		}
		const fn = footnoteDefRe.exec(l);
		if (fn) notes.push(referenceKey(fn[1]));
	});
	if (links.size === 0 && notes.length === 0) return NO_REFERENCES;
	const noteSet = new Set(notes);
	const prose = lines.filter((_, i) => !code.has(i)).join('\n');
	const used: string[] = [];
	for (const m of prose.matchAll(/\[\^([^\]\s]+)\](?!:)/gu)) {
		const k = referenceKey(m[1]);
		if (noteSet.has(k) && !used.includes(k)) used.push(k);
	}
	const order = [...used, ...[...new Set(notes)].filter((k) => !used.includes(k))];
	return { links, footnotes: new Map(order.map((id, n) => [id, n + 1])) };
}

// ---------- tables ----------

const delimiterRe = /^[ \t]*\|?(?:[ \t]*:?-+:?[ \t]*\|)*[ \t]*:?-+:?[ \t]*\|?[ \t]*$/u;

function formulaRanges(s: string): [number, number][] {
	return s.includes('$') ? inlinePieces(s).filter((p) => p.kind === 'Math').map((p) => [p.start, p.end]) : [];
}

/** A row's cells: what is between the "|"; "\|" is a "|" in a cell, and so is one in `code` or in a $formula$. */
export function tableCells(line: string): string[] {
	let s = line.trim();
	if (s.startsWith('|')) s = s.slice(1);
	if (s.endsWith('|') && !s.endsWith('\\|')) s = s.slice(0, -1);
	const cells: string[] = [];
	let cell = '';
	const formulas = formulaRanges(s);
	let code = false;
	for (let i = 0; i < s.length; i++) {
		const c = s[i];
		if (formulas.some(([a, b]) => i >= a && i < b)) cell += c;
		else if (c === '\\' && s[i + 1] === '|') {
			cell += '|';
			i++;
		} else if (c === '`') {
			code = !code;
			cell += c;
		} else if (c === '|' && !code) {
			cells.push(cell.trim());
			cell = '';
		} else cell += c;
	}
	cells.push(cell.trim());
	return cells;
}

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
	const todo = todoLineRe.exec(l);
	if (todo) return { kind: 'Todo', text: todo[2], line: i, done: todo[1].toLowerCase() === 'x', level: listLevel(l) };
	const b = bulletLineRe.exec(l);
	if (b) return { kind: 'Bullet', text: b[1], line: i, level: listLevel(l) };
	const num = numberedLineRe.exec(l);
	if (num) return { kind: 'Numbered', text: num[3], line: i, marker: num[1] + num[2], level: listLevel(l) };
	const q = l.length < 20000 ? quoteLineRe.exec(l) : null;
	if (q) return { kind: 'Quote', text: q[2], line: i, level: (q[1].match(/>/g)?.length ?? 1) - 1 };
	return { kind: 'Paragraph', text: l, line: i };
}

const LIST_KINDS = new Set<BlockKind>(['Todo', 'Bullet', 'Numbered']);
/** How far in a list item can go in a text note's preview. */
export const MAX_LEVEL = 3;

function indentWidth(line: string): number {
	let w = 0;
	for (const c of line) {
		if (c === ' ') w++;
		else if (c === '\t') w += 4;
		else break;
	}
	return w;
}

/** Each list item as far in as its indent puts it under the items above, up to [MAX_LEVEL]. */
function nested(blocks: Block[], lines: string[]): Block[] {
	const indents: number[] = [];
	return blocks.map((b) => {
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

const calloutRe = /^\[!([\p{L}][\p{L}\p{N}_-]*)\]([+-]?)[ \t]*(.*)$/u;

/** The lines of a quote, one after the other at the same depth, in one block; "[!TIP]" makes it a callout. */
function quotes(blocks: Block[]): Block[] {
	const out: Block[] = [];
	let lastLine = -2;
	for (const b of blocks) {
		const prev = out[out.length - 1];
		const next = b.line === lastLine + 1 && prev?.kind === 'Quote';
		const opensCallout = b.kind === 'Quote' && calloutRe.test(b.text.trim());
		if (next && !opensCallout && ((b.kind === 'Quote' && prev.level === b.level) || b.kind === 'Paragraph')) {
			out[out.length - 1] = { ...prev, text: prev.text + '\n' + b.text };
		} else out.push(b);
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

function goesOnFootnote(lines: string[], i: number, fences: Map<number, Fence>): boolean {
	const l = lines[i];
	return (
		indentWidth(l) >= 2 &&
		!fences.has(i) &&
		!footnoteDefRe.test(l) &&
		!isLinkDefinition(l) &&
		tableAt(lines, i) == null &&
		lineBlock(l, i)?.kind === 'Paragraph'
	);
}

/**
 * The blocks of a note's text, each with the number of its line. With [perLine] every line is a block of its own and
 * an item is at most one step in, as a list reads its items.
 */
export function parseBlocks(body: string, perLine = false): Block[] {
	const raw = body.split('\n');
	const lines = withoutMarkdownComments(body).split('\n');
	const fences = new Map<number, Fence>();
	if (!perLine) for (const f of fencesIn(raw)) fences.set(f.open, f);
	const out: Block[] = [];
	const footnotes = new Set<string>();
	let i = 0;
	while (i < lines.length) {
		const fence = fences.get(i);
		if (fence) {
			const text =
				fence.open === fence.close
					? mathLineRe.exec(raw[fence.open])![1].trim()
					: raw.slice(fence.open + 1, fence.close).map((l) => outdent(l, fence.indent)).join('\n');
			out.push({ kind: fence.math ? 'Math' : 'Code', text, line: fence.open, marker: fence.info });
			i = fence.close + 1;
			continue;
		}
		if (!perLine) {
			if (isLinkDefinition(lines[i])) {
				i++;
				continue;
			}
			const fn = footnoteDefRe.exec(lines[i]);
			if (fn) {
				const id = fn[1];
				const line = i;
				const words = [fn[2]];
				while (i + 1 < lines.length && goesOnFootnote(lines, i + 1, fences)) words.push(lines[++i].trim());
				const key = referenceKey(id);
				if (!footnotes.has(key)) {
					footnotes.add(key);
					out.push({ kind: 'Footnote', text: words.join(' ').trim(), line, marker: id });
				}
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
		}
		const b = lineBlock(lines[i], i);
		if (b) out.push(b);
		i++;
	}
	if (perLine) return out.map((b) => (b.kind === 'Quote' ? { ...b, level: 0 } : b));
	const refs = noteReferences(body);
	return quotes(nested(out, raw)).map((b) => (b.kind === 'Footnote' ? { ...b, level: refs.footnotes.get(referenceKey(b.marker!)) ?? 0 } : b));
}

// ---------- prose ----------

/**
 * [text] with what isn't prose blanked out: code blocks, formulas, links, web addresses, `code` and escaped marks.
 * Spaces take their place, so lines and positions stay. A "#" or "&" in there isn't a #tag or an &project.
 */
export function proseOnly(text: string): string {
	const lines = text.split('\n');
	const fences = fencesIn(lines);
	const gone = new Set<number>();
	lines.forEach((l, i) => {
		if (fences.some((f) => i >= f.open && i <= f.close) || isLinkDefinition(l)) gone.add(i);
	});
	const outside = gone.size === 0 ? text : lines.map((l, i) => (gone.has(i) ? ' '.repeat(l.length) : l)).join('\n');
	const refs = noteReferences(text);
	// line by line: a range never crosses a line
	const out: string[] = [];
	let changed = false;
	for (const line of outside.split('\n')) {
		const ranges = /[\\`$[<hHwW*_~=#]/.test(line) ? opaqueRanges(line, refs) : [];
		if (ranges.length === 0) {
			out.push(line);
			continue;
		}
		changed = true;
		const chars = line.split('');
		for (const [a, b] of ranges) for (let k = a; k < b; k++) chars[k] = ' ';
		out.push(chars.join(''));
	}
	return changed ? out.join('\n') : outside;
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
