import { DIAGRAM_LANGUAGE } from './diagrams';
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
import { inlinePieces, NO_REFERENCES, type References } from './markdownInline';

/*
 * A note's text as it looks while it is written, its Markdown rendered as it is typed (logic/notes/LiveMarkdown.kt):
 * headings big, **bold** bold, a link's words underlined, a to-do with its box. The text stays the one written; only
 * the way it is drawn changes. The marks that only say how words look ("**", "# ", a link's address) are out of sight,
 * and some are drawn as what they mean (a bullet's "•", a to-do's box, a quote's bar). On the lines with the cursor
 * every mark is there, faint, so that what is being written can be seen and changed: the editor decides which lines
 * those are (ui/notes/live.ts), these functions say what each line holds.
 *
 * Code blocks, diagrams, formulas and tables are drawn whole, and changed in an editor of their own (EmbedPanel); the
 * functions at the end say what the note's text becomes when one is written anew or taken away (NoteEmbeds.kt).
 */

export type Look = 'bold' | 'italic' | 'underline' | 'strike' | 'highlight' | 'code' | 'tag' | 'link' | 'quote' | 'done' | 'faint' | 'mark';

/** How a whole line looks. */
export type LineLook = 'h1' | 'h2' | 'h3' | 'h4' | 'rule' | 'table' | 'quote' | 'todo';

/** From [from] to [to] (not included) of a line, its words look [look]. */
export interface Span {
	from: number;
	to: number;
	look: Look;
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
	/** Marks out of sight, or faint on a line with the cursor. */
	marks: [number, number][];
	spans: Span[];
	/** A bullet's "-", "*" or "+", drawn as "•". */
	bullet: number | null;
	/** A to-do's "- [ ]" (five characters from [at]), drawn as its box. */
	todo: { at: number; done: boolean } | null;
	/** Each ">" of a quote, drawn as its bar. */
	quotes: number[];
	formulas: LineFormula[];
}

const commentRe = /<!--.*?(?:-->|$)/gu;

/** Line [l] as it looks, with the links its note defines ([refs]). */
export function liveLine(l: string, refs: References = NO_REFERENCES): LiveLine {
	const out: LiveLine = { look: null, marks: [], spans: [], bullet: null, todo: null, quotes: [], formulas: [] };
	if (l.trim() === '') return out;
	const style = (from: number, to: number, look: Look) => {
		if (from < to) out.spans.push({ from, to, look });
	};
	const hide = (from: number, to: number) => {
		if (from < to) out.marks.push([from, to]);
	};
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
			content(out, l.slice(rest), rest, refs, style, hide);
		}
		return out;
	}
	content(out, l, 0, refs, style, hide);
	return out;
}

type Styler = (from: number, to: number, look: Look) => void;
type Hider = (from: number, to: number) => void;

/** What a line holds after its quote marks, if any: [s], at [at] of the line. */
function content(out: LiveLine, s: string, at: number, refs: References, style: Styler, hide: Hider) {
	const heading = headingLineRe.exec(s);
	if (heading) {
		const depth = heading[1].length;
		if (out.look !== 'quote') out.look = depth === 1 ? 'h1' : depth === 2 ? 'h2' : depth === 3 ? 'h3' : 'h4';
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
			case 'Reference':
			case 'Footnote':
				style(a, b, 'link');
				break;
			case 'Link': {
				if (v.startsWith('<')) {
					hide(a, a + 1);
					hide(b - 1, b);
					style(a + 1, b - 1, 'link');
					break;
				}
				// a picture can't be drawn in a line: it stays as it is written
				if (p.image) {
					style(a, b, 'faint');
					break;
				}
				const words = p.words ?? '';
				if (words === '') {
					style(a, b, 'link');
					break;
				}
				hide(a, a + 1);
				hide(a + 1 + words.length, b);
				style(a + 1, a + 1 + words.length, 'link');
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

/** Whether [e] is on lines of its own, and not a formula in a line. */
export const isBlock = (e: Pick<Embed, 'kind'>) => e.kind !== 'formula';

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

/** [e] as it is in [text] now, which may have changed since it was read: still there or not. */
function stillIn(e: Embed, text: string): boolean {
	return e.end <= text.length && text.slice(e.innerStart, e.innerEnd) === e.source;
}

/**
 * [text] with [e] holding [source] instead: a code block's or a formula's lines, a formula's LaTeX, a table's lines.
 * A code block or a diagram takes [info] as its language. A formula in a line stays on one: its line breaks become
 * spaces.
 */
export function rewritten(e: Embed, text: string, source: string, info: string = e.info): string {
	if (!stillIn(e, text)) return text;
	const inner = e.kind === 'formula' ? source.replace(/\n/g, ' ') : source.replace(/\n+$/u, '');
	let out: string;
	if (e.kind === 'table') out = text.slice(0, e.start) + inner + text.slice(e.end);
	// a block that held nothing gets its lines before the closing fence, as lines of their own
	else if (isBlock(e) && e.innerStart === e.innerEnd && e.innerStart > e.start) {
		out = text.slice(0, e.innerStart) + (inner === '' ? '' : inner + '\n') + text.slice(e.innerEnd);
	} else out = text.slice(0, e.innerStart) + inner + text.slice(e.innerEnd);
	if ((e.kind !== 'code' && e.kind !== 'diagram') || info === e.info) return out;
	// the language, after the opening fence's marks
	const lineEnd = out.indexOf('\n', e.start) < 0 ? out.length : out.indexOf('\n', e.start);
	const marks = /^[ \t]*(`{3,}|~{3,})/u.exec(out.slice(e.start, lineEnd));
	return marks ? out.slice(0, e.start) + marks[0] + info.trim() + out.slice(lineEnd) : out;
}

/** [text] without [e]: a block with its line, a formula in a line alone. */
export function removed(e: Embed, text: string): string {
	if (!stillIn(e, text)) return text;
	if (!isBlock(e)) return text.slice(0, e.start) + text.slice(e.end);
	if (e.end < text.length && text[e.end] === '\n') return text.slice(0, e.start) + text.slice(e.end + 1);
	if (e.start > 0 && text[e.start - 1] === '\n') return text.slice(0, e.start - 1) + text.slice(e.end);
	return text.slice(0, e.start) + text.slice(e.end);
}

/** The table [source] (a table's lines) reads as, or null. */
export function tableOf(source: string): MarkdownTable | null {
	return tableAt(source.split('\n'), 0)?.[0] ?? null;
}

/**
 * [t] written in Markdown, as GitHub reads it: its header, the line of dashes with how each column lines up, its rows;
 * a "|" in a cell written "\|", but in `code` or a $formula$, where it can stay; a line break a space.
 */
export function tableMarkdown(t: MarkdownTable): string {
	const columns = Math.max(1, t.header.length, t.aligns.length, ...t.rows.map((r) => r.length));
	const row = (cells: string[]) => '| ' + Array.from({ length: columns }, (_, i) => cellMarkdown(cells[i] ?? '')).join(' | ') + ' |';
	const dash = (a: ColumnAlign | undefined) => (a === 'Center' ? ':-:' : a === 'End' ? '--:' : '---');
	const dashes = '| ' + Array.from({ length: columns }, (_, i) => dash(t.aligns[i])).join(' | ') + ' |';
	return [row(t.header), dashes, ...t.rows.map(row)].join('\n');
}

/** A cell as a table's line holds it: tableCells reads it back as [cell]. */
function cellMarkdown(cell: string): string {
	const s = cell.replace(/\n/g, ' ').trim();
	if (!s.includes('|')) return s;
	const formulas = inlinePieces(s)
		.filter((p) => p.kind === 'Math')
		.map((p) => [p.start, p.end] as const);
	let out = '';
	let code = false;
	for (let i = 0; i < s.length; i++) {
		const c = s[i];
		if (formulas.some(([a, b]) => i >= a && i < b)) out += c;
		else if (c === '`') {
			code = !code;
			out += c;
		} else if (c === '|' && !code) out += '\\|';
		else out += c;
	}
	return out;
}

/**
 * Whether place [at] of [text] is in a code block or a formula on lines of its own, one being written too: where a
 * keyboard shouldn't correct what is written. Reads the text only up to [at]'s line.
 */
export function inPlainBlock(text: string, at: number): boolean {
	const a = Math.max(0, Math.min(at, text.length));
	const lineEnd = text.indexOf('\n', a) < 0 ? text.length : text.indexOf('\n', a);
	const before = text.slice(0, lineEnd);
	if (!before.includes('```') && !before.includes('~~~') && !before.includes('$$')) return false;
	const lines = before.split('\n');
	const line = lines.length - 1;
	return fencesIn(lines, true).some((f) => line >= f.open && line <= f.close);
}

/**
 * Whether "$$" was just typed, [before] becoming [after] with the cursor at [cursor] after the second "$": a formula to
 * write in its editor. Its "$$" is from [at]; [alone], it is a formula on lines of its own (nothing else on its line),
 * else one in the line. Null when it is not: "$$$", "\$$", in `code`, or closing a formula or a code block being
 * written.
 */
export function formulaStarted(before: string, after: string, cursor: number): { at: number; alone: boolean } | null {
	if (after.length !== before.length + 1 || cursor < 2 || cursor > after.length) return null;
	if (after.slice(cursor - 2, cursor) !== '$$') return null;
	if (after.slice(0, cursor - 1) !== before.slice(0, cursor - 1) || after.slice(cursor) !== before.slice(cursor - 1)) return null;
	const at = cursor - 2;
	if (at > 0 && (after[at - 1] === '$' || after[at - 1] === '\\')) return null;
	if (cursor < after.length && after[cursor] === '$') return null;
	const lineStart = after.lastIndexOf('\n', at - 1) + 1;
	// in `code` of its line
	if ((after.slice(lineStart, at).match(/`/g)?.length ?? 0) % 2 === 1) return null;
	// its line in a block, a closed one or one being written, as it was before the second "$"
	if (inPlainBlock(before, at)) return null;
	const lineEnd = after.indexOf('\n', cursor) < 0 ? after.length : after.indexOf('\n', cursor);
	const alone = after.slice(lineStart, at).trim() === '' && after.slice(cursor, lineEnd).trim() === '';
	return { at, alone };
}

/** [latex] written as a formula of its own lines ([block]) or in a line, as a note holds it. */
export function formulaMarkdown(latex: string, block: boolean): string {
	return block ? '$$\n' + latex.replace(/^\n+|\n+$/gu, '') + '\n$$' : '$' + latex.replace(/\n/g, ' ').trim() + '$';
}

/**
 * The formula just started with "$$" (from [at] to [at] + 2 of [text]) as its editor left it: [latex] written in their
 * place, writing going on past it (on the line after one on lines of its own). Nothing written: the "$$" stay, as two
 * dollars that open nothing ("\$\$"); [latex] null (Delete): they go. The text, and where the cursor goes; null when
 * the "$$" aren't there any more.
 */
export function newFormula(text: string, at: number, block: boolean, latex: string | null): { text: string; cursor: number } | null {
	if (text.slice(at, at + 2) !== '$$') return null;
	if (latex == null) return { text: text.slice(0, at) + text.slice(at + 2), cursor: at };
	if (latex.trim() === '') return { text: text.slice(0, at) + '\\$\\$' + text.slice(at + 2), cursor: at + 4 };
	if (block) {
		const formula = formulaMarkdown(latex, true);
		const rest = text.slice(at + 2).replace(/^ +/u, '');
		return { text: text.slice(0, at) + formula + (rest.startsWith('\n') ? rest : '\n' + rest), cursor: at + formula.length + 1 };
	}
	const formula = formulaMarkdown(latex, false);
	return { text: text.slice(0, at) + formula + text.slice(at + 2), cursor: at + formula.length };
}
