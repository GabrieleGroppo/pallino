import { DIAGRAM_LANGUAGE } from './diagrams';
import { imageLineRe } from './noteImages';
import { taskRefOf } from './noteTaskRefs';
import {
	bulletLineRe,
	fencesIn,
	headingEndRe,
	headingLineRe,
	isLinkDefinition,
	numberedLineRe,
	quoteLineRe,
	ruleLineRe,
	tableAt,
	todoLineRe,
	type ColumnAlign,
	type MarkdownTable
} from './markdownBlocks';
import { inlinePieces, NO_REFERENCES, unescape, webAddress, type References } from './markdownInline';

/*
 * A note's text as it looks while it is written, its Markdown rendered as it is typed (logic/notes/LiveMarkdown.kt):
 * headings big, **bold** bold, a link's words underlined, a to-do with its box. The text stays the one written; only
 * the way it is drawn changes. The marks that only say how words look ("**", "# ", a link's address) are out of sight,
 * and some are drawn as what they mean (a bullet's "•", a to-do's box, a quote's bar). On the lines with the cursor
 * every mark is there, faint, so that what is being written can be seen and changed: the editor decides which lines
 * those are (ui/notes/live.ts), these functions say what each line holds.
 *
 * Code blocks, diagrams, formulas and tables are drawn whole: the first three are written out while the cursor is on
 * them, a table is written in its cells (tableEdit.ts).
 */

export type Look = 'bold' | 'italic' | 'underline' | 'strike' | 'highlight' | 'code' | 'tag' | 'link' | 'quote' | 'done' | 'faint' | 'mark';

/** How a whole line looks. */
export type LineLook = 'h1' | 'h2' | 'h3' | 'h4' | 'rule' | 'table' | 'quote' | 'todo';

/** From [from] to [to] (not included) of a line, its words look [look]. */
export interface Span {
	from: number;
	to: number;
	look: Look;
	/** A link's address, when it is one a click can open (webAddress): the preview's own. */
	href?: string | null;
}

/** A formula in a line: from [from] to [to] of it, with its marks; [latex] what it holds. */
export interface LineFormula {
	from: number;
	to: number;
	latex: string;
}

/** What a line of a note holds, in places of the line. */
export interface LiveLine {
	look: LineLook | null;
	/** How deep a heading in a callout is (its line looks as the quote's), 1 to 6. */
	heading?: number;
	/** Marks out of sight, or faint on a line with the cursor. */
	marks: [number, number][];
	spans: Span[];
	/** A bullet's "-", "*" or "+", drawn as "•". */
	bullet: number | null;
	/** A to-do's "- [ ]" (five characters from [at]), drawn as its box. */
	todo: { at: number; done: boolean } | null;
	/** Each ">" of a quote, drawn as its line. */
	quotes: number[];
	formulas: LineFormula[];
}

const commentRe = /<!--.*?(?:-->|$)/gu;

/**
 * Line [l] as it looks, with the links its note defines ([refs]). A quote has the styles of its words in it, and no
 * blocks: a "# " or a "- " there is of its words. A [callout] has headings, lists and to-dos.
 */
export function liveLine(l: string, refs: References = NO_REFERENCES, titleAt = 0, callout = false): LiveLine {
	const out: LiveLine = { look: null, marks: [], spans: [], bullet: null, todo: null, quotes: [], formulas: [] };
	if (l.trim() === '') return out;
	const style = (from: number, to: number, look: Look, href?: string | null) => {
		if (from < to) out.spans.push(href ? { from, to, look, href } : { from, to, look });
	};
	const hide = (from: number, to: number) => {
		if (from < to) out.marks.push([from, to]);
	};
	if (titleAt) {
		inline(l.slice(titleAt), titleAt, refs, out, style, hide);
		return out;
	}
	// what only says where a link goes is faint
	if (isLinkDefinition(l)) {
		style(0, l.length, 'faint');
		return out;
	}
	if (ruleLineRe.test(l)) {
		out.look = 'rule';
		hide(0, l.length);
		return out;
	}
	if (l.trimStart().startsWith('|')) {
		// a row that isn't in a table: its "|" faint, in the typewriter font
		out.look = 'table';
		for (let i = 0; i < l.length; i++) if (l[i] === '|') style(i, i + 1, 'mark');
		return out;
	}
	const quote = quoteLineRe.exec(l);
	if (quote) {
		const marks = quote[1];
		const start = l.indexOf(marks);
		for (let i = 0; i < marks.length; i++) if (marks[i] === '>') out.quotes.push(start + i);
		out.look = 'quote';
		const rest = start + marks.length;
		if (rest < l.length) {
			style(rest, l.length, 'quote');
			if (callout && out.quotes.length === 1) content(out, l.slice(rest), rest, refs, style, hide);
			else inline(l.slice(rest), rest, refs, out, style, hide);
		}
		return out;
	}
	content(out, l, 0, refs, style, hide);
	return out;
}

type Styler = (from: number, to: number, look: Look, href?: string | null) => void;
type Hider = (from: number, to: number) => void;

/** What a line holds after its quote marks, if any: [s], at [at] of the line. */
function content(out: LiveLine, s: string, at: number, refs: References, style: Styler, hide: Hider) {
	const heading = headingLineRe.exec(s);
	if (heading) {
		const depth = heading[1].length;
		if (out.look !== 'quote') out.look = depth === 1 ? 'h1' : depth === 2 ? 'h2' : depth === 3 ? 'h3' : 'h4';
		else out.heading = depth;
		const words = heading[2];
		const first = s.length - words.length;
		hide(at, at + first);
		if (words === '') return;
		// "## Title ##": the closing "#"s go too
		const close = headingEndRe.exec(words);
		const end = close ? close.index : words.length;
		hide(at + first + end, at + s.length);
		inline(words.slice(0, end), at + first, refs, out, style, hide);
		return;
	}
	const todo = todoLineRe.exec(s);
	if (todo) {
		const mark = s.length - s.trimStart().length;
		const done = todo[1].trim() !== '';
		if (out.look !== 'quote') out.look = 'todo';
		out.todo = { at: at + mark, done };
		const words = todo[2];
		if (words === '') return;
		const first = s.length - words.length;
		if (done) style(at + first, at + s.length, 'done');
		inline(words, at + first, refs, out, style, hide);
		return;
	}
	const bullet = bulletLineRe.exec(s);
	if (bullet) {
		out.bullet = at + (s.length - s.trimStart().length);
		const words = bullet[1];
		if (words !== '') inline(words, at + s.length - words.length, refs, out, style, hide);
		return;
	}
	const numbered = numberedLineRe.exec(s);
	if (numbered) {
		const words = numbered[3];
		if (words !== '') inline(words, at + s.length - words.length, refs, out, style, hide);
		return;
	}
	inline(s, at, refs, out, style, hide);
}

/** The words of a line, [s], at [at]: comments faint, and the rest's styles. */
function inline(s: string, at: number, refs: References, out: LiveLine, style: Styler, hide: Hider) {
	if (!s.includes('<!--')) return styles(s, at, refs, out, style, hide, 0);
	let last = 0;
	for (const c of s.matchAll(commentRe)) {
		styles(s.slice(last, c.index), at + last, refs, out, style, hide, 0);
		style(at + c.index!, at + c.index! + c[0].length, 'faint');
		last = c.index! + c[0].length;
	}
	styles(s.slice(last), at + last, refs, out, style, hide, 0);
}

/** The inline Markdown of [s], at [at]: styles inside styles and in a link's words. */
function styles(s: string, at: number, refs: References, out: LiveLine, style: Styler, hide: Hider, depth: number) {
	if (depth > 6) return;
	for (const p of inlinePieces(s, refs)) {
		const a = at + p.start;
		const b = at + p.end;
		const v = s.slice(p.start, p.end);
		switch (p.kind) {
			case 'Escape':
				hide(a, a + 1);
				break;
			case 'Code':
				hide(a, a + p.marks);
				hide(b - p.marks, b);
				style(a + p.marks, b - p.marks, 'code');
				break;
			case 'Math':
				// drawn whole, or as it is written, without styles
				out.formulas.push({ from: a, to: b, latex: v.slice(p.marks, v.length - p.marks) });
				break;
			case 'Url':
				style(a, b, 'link', webAddress(v));
				break;
			case 'Reference': {
				const address = refs.links.get(p.target!);
				style(a, b, 'link', address ? webAddress(address) : null);
				break;
			}
			case 'Footnote':
				style(a, b, 'link');
				break;
			case 'Link': {
				const href = webAddress(unescape(p.target ?? ''));
				if (v.startsWith('<')) {
					hide(a, a + 1);
					hide(b - 1, b);
					style(a + 1, b - 1, 'link', href);
					break;
				}
				// a picture can't be drawn in a line: it stays as it is written
				if (p.image) {
					style(a, b, 'faint');
					break;
				}
				const words = p.words ?? '';
				if (words === '') {
					style(a, b, 'link', href);
					break;
				}
				hide(a, a + 1);
				hide(a + 1 + words.length, b);
				style(a + 1, a + 1 + words.length, 'link', href);
				styles(words, a + 1, refs, out, style, hide, depth + 1);
				break;
			}
			case 'Style': {
				const n = p.marks;
				if (n === 0) {
					style(a, b, 'tag');
					break;
				}
				hide(a, a + n);
				hide(b - n, b);
				for (const look of looksOf(p.style ?? '*', n)) style(a + n, b - n, look);
				styles(v.slice(n, v.length - n), a + n, refs, out, style, hide, depth + 1);
				break;
			}
		}
	}
}

/** What a style written with [n] marks [mark] makes of its words, as the preview reads it (inlineSegments). */
function looksOf(mark: string, n: number): Look[] {
	switch (mark) {
		case '*':
			return [...(n >= 2 ? (['bold'] as const) : []), ...(n !== 2 ? (['italic'] as const) : [])];
		case '_':
			return n === 3 ? ['bold', 'underline'] : n === 2 ? ['bold'] : ['underline'];
		case '~':
			return ['strike'];
		case '=':
			return ['highlight'];
		default:
			return [];
	}
}

// ---------- the parts drawn whole ----------

export type EmbedKind = 'code' | 'diagram' | 'math' | 'table' | 'formula';

/**
 * The blocks of a note's [lines]: [from] to [to], its lines (from 0, both included). [closed] code blocks, diagrams
 * and formulas, and tables, can be drawn whole; one being written (its fence not closed yet) stays as it is written,
 * code in the typewriter font. [info] is a code block's language.
 */
export interface LiveBlock {
	kind: 'code' | 'diagram' | 'math' | 'table';
	from: number;
	to: number;
	info: string;
	closed: boolean;
}

/** The code blocks, formulas and tables of [lines], in order. */
export function liveBlocks(lines: string[]): LiveBlock[] {
	const out: LiveBlock[] = [];
	const fences = fencesIn(lines, true);
	let f = 0;
	let i = 0;
	while (i < lines.length) {
		const fence = fences[f];
		if (fence && fence.open === i) {
			const closed = fence.close < lines.length;
			const kind = fence.math ? 'math' : fence.info.toLowerCase() === DIAGRAM_LANGUAGE ? 'diagram' : 'code';
			out.push({ kind, from: fence.open, to: Math.min(fence.close, lines.length - 1), info: fence.info, closed });
			i = fence.close + 1;
			f++;
			continue;
		}
		const t = lines[i].includes('|') ? tableAt(lines, i) : null;
		if (t) {
			out.push({ kind: 'table', from: i, to: t[1], info: '', closed: true });
			i = t[1] + 1;
			continue;
		}
		i++;
	}
	return out;
}

/** What a line that opens or closes a code block or a formula holds, or one that defines a link. */
const opensRe = /`{3}|~{3}|\$\$|\]:/u;

/**
 * Whether the blocks and the links of a note are the same, on the same lines, once its line [before] is [after]: true
 * when neither has what makes one. A table's row under its header ([row]) can change as long as it stays a row.
 */
export function keepsBlocks(before: string, after: string, row = false): boolean {
	if (before === after) return true;
	if (opensRe.test(before) || opensRe.test(after)) return false;
	return row ? before.includes('|') && after.includes('|') : !before.includes('|') && !after.includes('|');
}

/**
 * A part of the text drawn whole: from [start] to [end] (not included) of the note's text, what it holds ([source]:
 * the code, the LaTeX, the table's lines) from [innerStart] to [innerEnd]; [info] is a code block's language.
 */
export interface Embed {
	kind: EmbedKind;
	start: number;
	end: number;
	innerStart: number;
	innerEnd: number;
	source: string;
	info: string;
}

/**
 * The embed of [block] in [text], whose lines start at [starts] (the place of each line's first character): what it
 * holds, from where to where.
 */
export function blockEmbed(text: string, block: LiveBlock, lineStart: (line: number) => number, lineEnd: (line: number) => number): Embed {
	const start = lineStart(block.from);
	const end = lineEnd(block.to);
	if (block.kind === 'table') return { kind: 'table', start, end, innerStart: start, innerEnd: end, source: text.slice(start, end), info: '' };
	let a: number;
	let b: number;
	if (block.from === block.to) {
		// "$$ x $$", a formula of one line
		const line = text.slice(start, end);
		a = start + line.indexOf('$$') + 2;
		b = start + line.lastIndexOf('$$');
	} else if (block.to === block.from + 1) {
		a = lineStart(block.to);
		b = a;
	} else {
		a = lineStart(block.from + 1);
		b = lineStart(block.to) - 1;
	}
	return { kind: block.kind, start, end, innerStart: a, innerEnd: b, source: text.slice(a, b), info: block.info };
}

/** The table [source] (a table's lines) reads as, or null. */
export function tableOf(source: string): MarkdownTable | null {
	return tableAt(source.split('\n'), 0)?.[0] ?? null;
}

/** The lines (from 0) that are of a block, not words: code, formulas, tables, pictures, rules and tasks. */
export function blockLines(lines: string[]): Set<number> {
	const out = new Set<number>();
	for (const b of liveBlocks(lines)) for (let n = b.from; n <= b.to; n++) out.add(n);
	lines.forEach((l, n) => {
		if (l.length < 2000 && (imageLineRe.test(l) || ruleLineRe.test(l) || taskRefOf(l))) out.add(n);
	});
	return out;
}
