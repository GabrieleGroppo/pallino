/*
 * What the bar of the note's editor does to the text: marks around words (bold, highlight…), what starts a line (a
 * heading, a to-do…), and blocks of their own (a table, a callout…). Pallino's Markdown (markdownInline.ts): *italic*,
 * _underlined_, **bold**, ~~struck~~, ==highlighted==, `code`. Pure: the lines touched go in, one change comes out.
 */
import { letterOf } from './letteredLists';
import { wrapPieces } from './wrapMarks';

export type Mark = 'bold' | 'italic' | 'underline' | 'strike' | 'highlight' | 'code';
export type LineKind = 'text' | 'h1' | 'h2' | 'h3' | 'todo' | 'bullet' | 'number' | 'letter' | 'quote';

/** [from, to) of the text replaced by [insert], and what is selected then, counted in the new text. */
export interface TextEdit {
	from: number;
	to: number;
	insert: string;
	start: number;
	end: number;
}

export const MARKS: Readonly<Record<Mark, string>> = { bold: '**', italic: '*', underline: '_', strike: '~~', highlight: '==', code: '`' };

// ---- marks around words ----

const wordRe = /[\p{L}\p{N}]/u;

interface Run {
	at: number;
	length: number;
}

/** The runs of [char] in [line]: "**" is one of two. What a backslash keeps as it is, and what is in `code`, is no mark. */
function runsOf(line: string, char: string): Run[] {
	const out: Run[] = [];
	for (let i = 0; i < line.length; ) {
		if (line[i] === '\\') i += 2;
		else if (char !== '`' && line[i] === '`') {
			const close = line.indexOf('`', i + 1);
			i = close < 0 ? i + 1 : close + 1;
		} else if (line[i] === char) {
			let k = i;
			while (line[k] === char) k++;
			out.push({ at: i, length: k - i });
			i = k;
		} else i++;
	}
	return out;
}

/** Where [mark] is in [line]: from the first character of its opening to the last of its closing. */
export function markedIn(line: string, mark: Mark): { from: number; to: number; size: number }[] {
	const of = (char: string, sizes: number[]) => {
		const out: { from: number; to: number; size: number }[] = [];
		// a list's "* " starts its line: it opens nothing (a space follows it)
		const runs = runsOf(line, char);
		for (let i = 0; i < runs.length; i++) {
			const a = runs[i];
			const after = a.at + a.length;
			if (!sizes.includes(a.length) || after >= line.length || /\s/u.test(line[after])) continue;
			// snake_case is words
			if (char === '_' && a.at > 0 && wordRe.test(line[a.at - 1])) continue;
			const j = runs.findIndex(
				(b, k) =>
					k > i &&
					b.length === a.length &&
					b.at > after &&
					!/\s/u.test(line[b.at - 1]) &&
					!(char === '_' && b.at + b.length < line.length && wordRe.test(line[b.at + b.length]))
			);
			if (j < 0) continue;
			out.push({ from: a.at, to: runs[j].at + runs[j].length, size: a.length });
			i = j;
		}
		return out;
	};
	switch (mark) {
		case 'bold':
			return [...of('*', [2, 3]), ...of('_', [2, 3])];
		case 'italic':
			return of('*', [1, 3]);
		case 'underline':
			return of('_', [1, 3]);
		case 'strike':
			return of('~', [2]);
		case 'highlight':
			return of('=', [2]);
		case 'code':
			return of('`', [1]);
	}
}

/** The marks the words [from, to) of [line] are in. */
export function marksAt(line: string, from: number, to: number): Mark[] {
	return (Object.keys(MARKS) as Mark[]).filter((m) => markedIn(line, m).some((r) => r.from <= from && to <= r.to && (from < to || (r.from < from && to < r.to))));
}

/**
 * [mark] around the words selected in [text], or taken off when they all have it. With nothing selected it is the word
 * the cursor is in, or a pair of marks to write in. A style ends with its line, so each line has its own (wrapPieces).
 */
export function toggleMark(text: string, from: number, to: number, mark: Mark): TextEdit {
	const sign = MARKS[mark];
	const lineFrom = (at: number) => text.lastIndexOf('\n', at - 1) + 1;
	const lineTo = (at: number) => {
		const nl = text.indexOf('\n', at);
		return nl < 0 ? text.length : nl;
	};
	/** The marked piece of the line around [a, b), in the text's own places. */
	const around = (a: number, b: number) => {
		const start = lineFrom(a);
		const r = markedIn(text.slice(start, lineTo(a)), mark).find((x) => start + x.from <= a && b <= start + x.to && (a < b || (start + x.from < a && b < start + x.to)));
		return r ? { from: start + r.from, to: start + r.to } : null;
	};
	const n = sign.length;

	if (from === to) {
		const r = around(from, to);
		if (r) {
			const inner = text.slice(r.from + n, r.to - n);
			const at = Math.min(Math.max(from - n, r.from), r.from + inner.length);
			return { from: r.from, to: r.to, insert: inner, start: at, end: at };
		}
		let a = from;
		let b = to;
		while (a > 0 && wordRe.test(text[a - 1])) a--;
		while (b < text.length && wordRe.test(text[b])) b++;
		// the pair just put, with nothing in it yet, goes
		if (a === b && text.slice(from - n, from) === sign && text.slice(to, to + n) === sign && text[from - n - 1] !== sign[0] && text[to + n] !== sign[0])
			return { from: from - n, to: to + n, insert: '', start: from - n, end: from - n };
		return { from: a, to: b, insert: sign + text.slice(a, b) + sign, start: from + n, end: from + n };
	}

	const pieces = wrapPieces(text, from, to);
	if (pieces.length === 0) return { from, to, insert: text.slice(from, to), start: from, end: to };
	const marked = pieces.map(([a, b]) => around(a, b));
	// each piece as it becomes: one that has the mark already loses it, when they all have it
	const off = marked.every((r) => r != null);
	let insert = '';
	let start = -1;
	let end = -1;
	const first = Math.min(from, ...marked.map((r) => r?.from ?? from));
	let at = first;
	pieces.forEach(([a, b], i) => {
		const r = marked[i];
		if (off && r) {
			insert += text.slice(at, r.from);
			const inner = text.slice(r.from + n, r.to - n);
			// the words that were selected, not a mark of theirs that stays
			const inside = (p: number) => first + insert.length + Math.min(Math.max(p - r.from - n, 0), inner.length);
			if (start < 0) start = inside(a);
			end = inside(b);
			insert += inner;
			at = r.to;
		} else if (r) {
			insert += text.slice(at, b);
			if (start < 0) start = first + insert.length - (b - a);
			end = first + insert.length;
			at = b;
		} else {
			insert += text.slice(at, a) + sign;
			if (start < 0) start = first + insert.length;
			insert += text.slice(a, b);
			end = first + insert.length;
			insert += sign;
			at = b;
		}
	});
	const last = Math.max(to, at);
	insert += text.slice(at, last);
	return { from: first, to: last, insert, start, end };
}

// ---- what starts a line ----

/** A line as its quote's ">", its indent, its mark and its words. */
const lineRe = /^((?:[ \t]{0,3}>[ \t]?)*)([ \t]*)(#{1,6}[ \t]+|[-*+][ \t]+\[[ xX]\][ \t]+|[-*+][ \t]+|\d{1,9}[.)][ \t]+)?(.*)$/u;

/** The same of an item with a letter ("b. "). A line that looks like one can be words: whoever asks knows ([lettered]). */
const letterRe = /^((?:[ \t]{0,3}>[ \t]?)*)([ \t]*)([a-c]?[a-z][.)][ \t]+)(.*)$/u;
/** "b. " with nothing after: an item to be written, whatever is above it. */
const emptyLetterRe = /^(?:[ \t]{0,3}>[ \t]?)*[ \t]*[a-z][.)][ \t]+$/u;

function partsOf(line: string, lettered = emptyLetterRe.test(line)) {
	const m = (lettered && letterRe.exec(line)) || lineRe.exec(line)!;
	return { quote: m[1], indent: m[2], mark: m[3] ?? '', words: m[4] };
}

/** How many quotes [line] is in, one inside of the other; a callout counts as one. */
export const quoteDepth = (line: string) => partsOf(line).quote.split('>').length - 1;

/**
 * What [line] is; [lettered]: it is of a list with letters (letteredLists.ts), which only the lines above it tell. A
 * quote holds words and nothing else: a "- " in it is of its words. A [callout] holds headings and lists.
 */
export function lineKind(line: string, lettered = false, callout = false): LineKind {
	const { quote, mark } = partsOf(line, lettered);
	if (quote !== '' && (!callout || quoteDepth(line) > 1)) return 'quote';
	const t = mark.trim();
	if (t.startsWith('#')) return t.length === 1 ? 'h1' : t.length === 2 ? 'h2' : 'h3';
	if (/\[[ xX]\]$/.test(t)) return 'todo';
	if (/^\d/.test(t)) return 'number';
	if (/^[a-z]/.test(t)) return 'letter';
	if (t !== '') return 'bullet';
	return quote !== '' ? 'quote' : 'text';
}

const START: Partial<Record<LineKind, string>> = { h1: '# ', h2: '## ', h3: '### ', todo: '- [ ] ', bullet: '- ' };

/**
 * The lines of [text] (whole ones) as [kind], or plain again when they all are it already. The empty ones between them
 * stay empty; a line alone takes it even so. The words selected stay selected. [lettered] tells which of them (from 0)
 * are of a list with letters. Those in a [callout] stay in it, and its first line stays what it is. A line of a quote
 * is no heading or item: it leaves the quote to become one, and the other way round. A quote takes no [block]'s lines.
 */
export function toggleLines(text: string, from: number, to: number, kind: LineKind, lettered: (i: number) => boolean = () => false, callout: (i: number) => boolean = () => false, block: (i: number) => boolean = () => false): TextEdit {
	const lines = text.split('\n');
	const parts = lines.map((l, i) => partsOf(l, lettered(i)));
	const apart = (i: number) => (callout(i) && calloutHeadRe.test(lines[i])) || (kind === 'quote' && block(i));
	const full = lines.map((_, i) => i).filter((i) => lines[i].trim() !== '' && !apart(i));
	const each = full.length > 0 ? full : [...lines.keys()].filter((i) => !apart(i));
	const is = (i: number) => (kind === 'quote' ? parts[i].quote !== '' : lineKind(lines[i], lettered(i), callout(i)) === kind);
	const off = kind !== 'text' && each.every(is);
	/** An empty line is of a quote between two lines that are, not beside a block that stays out of it. */
	const beside = (i: number) => {
		let a = i, b = i;
		while (a >= 0 && lines[a].trim() === '') a--;
		while (b < lines.length && lines[b].trim() === '') b++;
		return (a >= 0 && apart(a)) || (b < lines.length && apart(b));
	};
	let number = 0;
	let start = from;
	let end = to;
	let oldAt = 0;
	let newAt = 0;
	const out = lines.map((line, i) => {
		const p = parts[i];
		const skip = apart(i) || (line.trim() === '' && full.length > 0 && (kind !== 'quote' || beside(i)));
		let quote = p.quote;
		let indent = p.indent;
		let mark = p.mark;
		if (!skip) {
			// a callout's own ">" stays
			if (kind !== 'quote') quote = callout(i) ? (/^[ \t]{0,3}>[ \t]?/.exec(quote)?.[0] ?? '') : '';
			if (kind === 'quote') {
				if (!off && quote === '') mark = indent = '';
				quote = off ? '' : quote || '> ';
			} else if (off || kind === 'text') {
				mark = '';
				if (!/^[-*+\da-z]/.test(p.mark)) indent = '';
			} else if (kind === 'number') mark = `${++number}. `;
			else if (kind === 'letter') mark = `${letterOf(++number)}. `;
			else {
				// a box already ticked stays so
				mark = kind === 'todo' && /\[[ xX]\]/.test(p.mark) ? p.mark : (START[kind] ?? '');
				if (kind.startsWith('h')) indent = '';
			}
		}
		const before = p.quote.length + p.indent.length + p.mark.length;
		const after = quote.length + indent.length + mark.length;
		const next = quote + indent + mark + p.words;
		const move = (at: number) => newAt + (at - oldAt <= before ? after : at - oldAt - before + after);
		if (from >= oldAt && from <= oldAt + line.length) start = move(from);
		if (to >= oldAt && to <= oldAt + line.length) end = move(to);
		oldAt += line.length + 1;
		newAt += next.length + 1;
		return next;
	});
	return { from: 0, to: text.length, insert: out.join('\n'), start, end };
}

// ---- links and blocks ----

const addressRe = /^(?:https?:\/\/|www\.)\S+$/iu;

/** A link: around the words selected, its address to write; around an address selected, its words. */
export function linkEdit(text: string, from: number, to: number): TextEdit {
	const words = text.slice(from, to);
	if (words === '' || addressRe.test(words)) {
		const address = words === '' ? 'https://' : words;
		return { from, to, insert: `[](${address})`, start: from + 1, end: from + 1 };
	}
	const start = from + words.length + 3;
	return { from, to, insert: `[${words}](https://)`, start, end: start + 'https://'.length };
}

export type Block = 'table' | 'code' | 'formula' | 'callout' | 'rule';

/**
 * A block of its own at [line], with the empty lines it needs from the ones around it ([before] and [after], null at the
 * note's ends). An empty line becomes it; the words of others go in a code block, a formula or a callout, and stay over
 * a table or a line. The change counts from the line's start.
 */
export function blockEdit(line: string, before: string | null, after: string | null, block: Block): TextEdit {
	// a list's item with nothing in it yet is empty too
	const empty = !line.includes('\n') && partsOf(line).words.trim() === '';
	const takes = block === 'code' || block === 'formula' || block === 'callout';
	const words = empty ? '' : line;
	let body: string;
	let start: number;
	let end: number;
	const at = (a: number, b = a) => {
		start = a;
		end = b;
	};
	start = end = 0;
	switch (block) {
		case 'table':
			body = '| Column | Column |\n| --- | --- |\n|  |  |';
			at(2, 8);
			break;
		case 'rule':
			body = '---\n';
			at(body.length);
			break;
		case 'callout':
			body = `> [!NOTE]\n${(words || '').split('\n').map((l) => `> ${l}`).join('\n')}`;
			at(body.length);
			break;
		default: {
			const fence = block === 'code' ? '```' : '$$';
			body = `${fence}\n${words}\n${fence}`;
			at(fence.length + 1, fence.length + 1 + words.length);
		}
	}
	return around(line, before, after, body, [start!, end!], empty || takes, block === 'rule');
}

/** [body] (a picture's line) as a block of its own at [line], as [blockEdit] puts its blocks; the cursor after it. */
export function insertBlock(line: string, before: string | null, after: string | null, body: string): TextEdit {
	const empty = !line.includes('\n') && partsOf(line).words.trim() === '';
	return around(line, before, after, `${body}\n`, [body.length + 1, body.length + 1], empty, true);
}

export type MakeBlock = (line: string, before: string | null, after: string | null) => TextEdit;

/**
 * [make]'s block put in a callout: [text] (whole lines), [before] and [after] are read without the callout's ">", and
 * every line of the block has it. At its first line ([head]) the block goes under it.
 */
export function inCallout(text: string, before: string | null, after: string | null, head: boolean, make: MakeBlock): TextEdit {
	const markRe = /^[ \t]{0,3}>[ \t]?/u;
	const mark = '> ';
	const inside = (line: string | null) => (line != null && markRe.test(line) ? line.replace(markRe, '') : null);
	const under = inside(after);
	if (head) {
		const edit = make('', null, under);
		const at = (n: number) => text.length + 1 + n + mark.length * edit.insert.slice(0, n).split('\n').length;
		return { from: text.length, to: text.length, insert: `\n${edit.insert}`.replace(/\n/g, `\n${mark}`), start: at(edit.start), end: at(edit.end) };
	}
	const words = text.split('\n').map((l) => l.replace(markRe, '')).join('\n');
	const above = inside(before);
	const edit = make(words, above != null && calloutHeadRe.test(above) ? null : above, under);
	const next = words.slice(0, edit.from) + edit.insert + words.slice(edit.to);
	const at = (n: number) => n + mark.length * next.slice(0, n).split('\n').length;
	return { from: 0, to: text.length, insert: next.replace(/^/gm, mark), start: at(edit.start), end: at(edit.end) };
}

/**
 * [make]'s block asked for in a quote, that holds words only: it goes under line [text], out of the quote; one made of
 * those words (code, a callout) takes them out of the quote, in its place.
 */
export function outOfQuote(text: string, before: string | null, after: string | null, make: MakeBlock): TextEdit {
	const words = text.split('\n').map((l) => l.slice(partsOf(l).quote.length)).join('\n');
	const edit = make(words, before, after);
	if (edit.from === 0) return { ...edit, to: text.length };
	const more = text.length - words.length;
	return { ...edit, from: text.length, to: text.length, start: edit.start + more, end: edit.end + more };
}

/** A callout's first line, with its ">" or without: "> [!TIP] Its title". */
export const calloutHeadRe = /^(?:[ \t]{0,3}>[ \t]?)?\[![\p{L}][\p{L}\p{N}_-]*\]/u;

/** [body] in place of [line], or after it, with the empty lines it needs; [select] counts in it. */
function around(line: string, before: string | null, after: string | null, body: string, select: [number, number], replaces: boolean, ended: boolean): TextEdit {
	// a table or a line under the words written: after them, with a line between
	const lead = replaces ? (before != null && before.trim() !== '' ? '\n' : '') : '\n\n';
	const tail = after == null ? (ended ? '' : '\n') : after.trim() !== '' ? '\n' : '';
	const from = replaces ? 0 : line.length;
	return { from, to: line.length, insert: lead + body + tail, start: from + lead.length + select[0], end: from + lead.length + select[1] };
}
