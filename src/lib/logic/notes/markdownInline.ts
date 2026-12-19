/*
 * The Markdown of a line, as Pallino reads it (logic/notes/MarkdownInline.kt): **bold**, *italic*, ***both***,
 * _underline_, __bold__, ___bold and underlined___, ~~strike~~, ==highlight==, `code`, $formulas$, links, #tags.
 *
 * The Kotlin version is one regular expression with possessive quantifiers, which JavaScript doesn't have
 * (docs/WEB.md, risk 1). Here it is a scanner that tries the same constructs in the same order at each position, and
 * gives up the way the possessive patterns do, without walking back: each attempt stops at the first character that
 * can't belong to it, so a line of 50 KB of "[" or of styles costs a walk, not a walk per character. Nesting goes
 * [MAX_DEPTH] styles deep; deeper, the text is shown as written.
 */

/** A piece of a line as it is shown: its [text] and its styles. */
export interface Seg {
	text: string;
	bold?: boolean;
	italic?: boolean;
	underline?: boolean;
	highlight?: boolean;
	strike?: boolean;
	tag?: boolean;
	/** The web address it opens ("https:", "mailto:" or "tel:"). */
	link?: string | null;
	/** `code`: shown as it is written, in a typewriter font. */
	code?: boolean;
	/** A footnote's mark: its [text] is the footnote's number. */
	footnote?: boolean;
	/** A formula: its [text] is its LaTeX, without the "$" around it. */
	math?: boolean;
}

/** What a note's text defines for its lines: "[id]: https://…" addresses and footnote numbers. */
export interface References {
	links: Map<string, string>;
	footnotes: Map<string, number>;
}

export const NO_REFERENCES: References = { links: new Map(), footnotes: new Map() };

/** How references are told apart: without case or the spaces at the ends, one space between words. */
export function referenceKey(id: string): string {
	return id.trim().toLowerCase().replace(/\s+/g, ' ');
}

const MAX_DEPTH = 6;

/** What a found piece is: [proseOnly] blanks everything but the styles. */
export type InlineKind = 'Link' | 'Reference' | 'Footnote' | 'Url' | 'Code' | 'Math' | 'Escape' | 'Style';

/** A construct found in a line: [start, end), what it is, and how many marks open and close a style. */
export interface Piece {
	start: number;
	end: number;
	kind: InlineKind;
	marks: number;
	/** For a style: which ("*", "_", "~", "=", "#"). */
	style?: string;
	/** For a link: its words and address. */
	words?: string;
	target?: string;
	image?: boolean;
}

const isLetterOrDigit = (c: string | undefined) => c !== undefined && /[\p{L}\p{N}]/u.test(c);
const isSpace = (c: string | undefined) => c !== undefined && /\s/u.test(c);
const isAsciiWord = (c: string | undefined) => c !== undefined && /[A-Za-z0-9_]/.test(c);
const isEscapable = (c: string | undefined) => c !== undefined && /[!-/:-@[-`{-~]/.test(c);

/** The end of the words of a link starting after "[" at [from], at its "]"; -1 when it isn't one. */
function linkWordsEnd(s: string, from: number): number {
	let j = from;
	while (j < s.length) {
		const c = s[j];
		if (c === ']') return j;
		if (c === '\n') return -1;
		if (c === '\\') {
			if (j + 1 >= s.length || s[j + 1] === '\n') return -1;
			j += 2;
			continue;
		}
		if (c === '[') {
			// brackets in pairs, one level: "[a [b] c](…)"; a "[" that doesn't close gives up the whole link
			let k = j + 1;
			while (k < s.length && s[k] !== ']' && s[k] !== '[' && s[k] !== '\\' && s[k] !== '\n') k++;
			if (s[k] !== ']') return -1;
			j = k + 1;
			continue;
		}
		j++;
	}
	return -1;
}

/** "(address "title")" right at [from]: its end and the address, or null. */
function linkDestination(s: string, from: number): { end: number; target: string } | null {
	if (s[from] !== '(') return null;
	let j = from + 1;
	while (isSpace(s[j]) && s[j] !== '\n') j++;
	const start = j;
	let target: string;
	if (s[j] === '<') {
		let k = j + 1;
		while (k < s.length && s[k] !== '>' && s[k] !== '<' && s[k] !== '\n') k++;
		if (s[k] !== '>') return null;
		target = s.slice(start, k + 1);
		j = k + 1;
	} else {
		while (j < s.length) {
			const c = s[j];
			if (c === '\\' && j + 1 < s.length) {
				j += 2;
			} else if (c === '(') {
				let k = j + 1;
				while (k < s.length && s[k] !== ')' && s[k] !== '(' && !isSpace(s[k])) k += s[k] === '\\' ? 2 : 1;
				if (s[k] !== ')') return null;
				j = k + 1;
			} else if (c === ')' || isSpace(c)) break;
			else j++;
		}
		target = s.slice(start, j);
	}
	// an optional title, "…" or '…'
	let k = j;
	while (isSpace(s[k]) && s[k] !== '\n') k++;
	if (k > j && (s[k] === '"' || s[k] === "'")) {
		const q = s[k];
		let t = k + 1;
		while (t < s.length && s[t] !== q && s[t] !== '\n') t += s[t] === '\\' ? 2 : 1;
		if (s[t] !== q) return null;
		j = t + 1;
		while (isSpace(s[j]) && s[j] !== '\n') j++;
	} else j = k;
	return s[j] === ')' ? { end: j + 1, target } : null;
}

/** The end of a style whose marks are [mark] × [n] and whose text can't hold [mark], from [i]; -1 if none. */
function plainStyleEnd(s: string, i: number, mark: string, n: number, wordEdges: boolean): number {
	const open = i + n;
	if (wordEdges && (isLetterOrDigit(s[i - 1]) || s[i - 1] === mark)) return -1;
	if (isSpace(s[open]) || s[open] === mark || open >= s.length) return -1;
	let k = open;
	const limit = Math.min(s.length, open + MAX_STYLE_SPAN);
	while (k < limit && s[k] !== mark && s[k] !== '\n') k++;
	if (k === open || s[k] !== mark) return -1;
	for (let m = 0; m < n; m++) if (s[k + m] !== mark) return -1;
	if (isSpace(s[k - 1])) return -1;
	const after = s[k + n];
	if (after === mark) return -1;
	if (wordEdges && isLetterOrDigit(after)) return -1;
	return k + n;
}

/**
 * How far a style's closing marks are looked for on a line. The Kotlin pattern looks to the end of the line, which on
 * a line of 50 KB with thousands of marks that never close costs a walk per mark; past this a style is left as
 * written. No style in a real note is longer.
 */
const MAX_STYLE_SPAN = 4000;

/** **bold** from [i]: its end, or -1. Its text can hold an *italic*; "**a *b***" ends with the last two. */
function boldEnd(s: string, i: number): number {
	const c = s[i + 2];
	if (c === undefined || isSpace(c) || c === '*') return -1;
	const limit = Math.min(s.length, i + 2 + MAX_STYLE_SPAN);
	for (let k = i + 3; k < limit; k++) {
		const ch = s[k];
		if (ch === '\n') return -1;
		if (ch !== '*' || s[k + 1] !== '*') continue;
		let close = k;
		while (s[close + 2] === '*') close++;
		if (!isSpace(s[close - 1])) return close + 2;
		k = close + 1;
	}
	return -1;
}

/** *italic* from [i]: its end, or -1. Its text can hold **bold** pairs. */
function italicEnd(s: string, i: number): number {
	if (isLetterOrDigit(s[i - 1]) || s[i - 1] === '*') return -1;
	const c = s[i + 1];
	if (c === undefined || isSpace(c) || (c === '*' && s[i + 2] !== '*')) return -1;
	const limit = Math.min(s.length, i + 1 + MAX_STYLE_SPAN);
	let k = i + 1;
	while (k < limit && s[k] !== '\n') {
		if (s[k] !== '*') {
			k++;
			continue;
		}
		if (s[k + 1] === '*') {
			// a **bold** inside: to its closing marks, or no italic
			if (isSpace(s[k + 2]) || s[k + 2] === '*') return -1;
			let close = k + 3;
			while (close < limit && s[close] !== '\n' && !(s[close] === '*' && s[close + 1] === '*')) {
				if (s[close] === '*') return -1;
				close++;
			}
			if (s[close] !== '*' || s[close + 1] !== '*' || isSpace(s[close - 1])) return -1;
			k = close + 2;
			continue;
		}
		if (k === i + 1 || isSpace(s[k - 1]) || isLetterOrDigit(s[k + 1])) return -1;
		return k + 1;
	}
	return -1;
}

/** A web address starting at [i] ("https://", "www."), without the punctuation that ends a sentence; or -1. */
function bareUrlEnd(s: string, i: number): number {
	const prev = s[i - 1];
	if (prev !== undefined && (isLetterOrDigit(prev) || '@/._-'.includes(prev))) return -1;
	const head = s.slice(i, i + 8).toLowerCase();
	let j: number;
	if (head.startsWith('https://')) j = i + 8;
	else if (head.startsWith('http://')) j = i + 7;
	else if (head.startsWith('www.')) j = i + 4;
	else return -1;
	while (j < s.length && !isSpace(s[j]) && s[j] !== '<' && s[j] !== '>' && s[j] !== '"') j++;
	const url = withoutTrailingPunctuation(s.slice(i, j));
	return url.length > (head.startsWith('www.') ? 4 : 8) ? i + url.length : -1;
}

/** The full stop, comma or bracket after an address belongs to the sentence; a bracket opened in it stays. */
export function withoutTrailingPunctuation(url: string): string {
	let u = url;
	const count = (ch: string) => [...u].filter((x) => x === ch).length;
	while (u.length > 0) {
		const c = u[u.length - 1];
		if (".,;:!?'\"*_~".includes(c)) u = u.slice(0, -1);
		else if (c === ')' && count(')') > count('(')) u = u.slice(0, -1);
		else if (c === ']' && count(']') > count('[')) u = u.slice(0, -1);
		else return u;
	}
	return u;
}

/** The address a link opens, or null when it isn't a web address, an e-mail or a phone number. */
export function webAddress(target: string): string | null {
	let t = target.trim();
	if (t.startsWith('<') && t.endsWith('>')) t = t.slice(1, -1);
	t = t.trim().replace(/ /g, '%20');
	if (t === '' || /[\s<>"]/u.test(t)) return null;
	const colon = t.indexOf(':');
	const scheme = colon > 0 ? t.slice(0, colon).toLowerCase() : '';
	if (scheme === 'http' || scheme === 'https') return t.length > scheme.length + 3 && t.slice(scheme.length).startsWith('://') ? t : null;
	if (scheme === 'mailto' || scheme === 'tel') return t.length > scheme.length + 1 ? t : null;
	if (t.toLowerCase().startsWith('www.') && t.length > 4) return `https://${t}`;
	if (/^[\w.%+-]+@[\w-]+(?:\.[\w-]+)+$/u.test(t)) return `mailto:${t}`;
	return null;
}

/** Every construct [s] has, in order, with the [refs] of its note. */
export function inlinePieces(s: string, refs: References = NO_REFERENCES): Piece[] {
	const out: Piece[] = [];
	let i = 0;
	const n = s.length;
	while (i < n) {
		const p = pieceAt(s, i, refs);
		if (p) {
			out.push(p);
			i = p.end;
		} else i++;
	}
	return out;
}

/** The construct starting at [i], tried in the order of the Kotlin pattern's alternatives; or null. */
function pieceAt(s: string, i: number, refs: References): Piece | null {
	const c = s[i];
	switch (c) {
		case '\\':
			return isEscapable(s[i + 1]) ? { start: i, end: i + 2, kind: 'Escape', marks: 0 } : null;
		case '`': {
			if (s[i + 1] === '`') {
				let k = i + 2;
				while (k < n(s) && s[k] !== '\n' && !(s[k] === '`' && s[k + 1] === '`')) k++;
				if (k > i + 2 && s[k] === '`' && s[k + 1] === '`') return { start: i, end: k + 2, kind: 'Code', marks: 2 };
			}
			let k = i + 1;
			while (k < n(s) && s[k] !== '`' && s[k] !== '\n') k++;
			return k > i + 1 && s[k] === '`' ? { start: i, end: k + 1, kind: 'Code', marks: 1 } : null;
		}
		case '$':
			return mathAt(s, i);
		case '!':
			return s[i + 1] === '[' ? linkAt(s, i, refs, true) : null;
		case '[':
			return linkAt(s, i, refs, false);
		case '<': {
			let k = i + 1;
			while (k < n(s) && s[k] !== '>' && s[k] !== '<' && !isSpace(s[k])) k++;
			if (s[k] !== '>') return null;
			const inner = s.slice(i + 1, k);
			if (/^(?:https?|mailto|tel):[^\s<>]+$/iu.test(inner) || /^[\w.%+-]+@[\w-]+(?:\.[\w-]+)+$/u.test(inner)) {
				return { start: i, end: k + 1, kind: 'Link', marks: 0, words: inner, target: inner };
			}
			return null;
		}
		case 'h':
		case 'H':
		case 'w':
		case 'W': {
			const end = bareUrlEnd(s, i);
			return end > 0 ? { start: i, end, kind: 'Url', marks: 0 } : null;
		}
		case '*': {
			if (s[i + 1] === '*' && s[i + 2] === '*') {
				const e = plainStyleEnd(s, i, '*', 3, false);
				if (e > 0) return { start: i, end: e, kind: 'Style', marks: 3, style: '*' };
			}
			if (s[i + 1] === '*') {
				const e = boldEnd(s, i);
				if (e > 0) return { start: i, end: e, kind: 'Style', marks: 2, style: '*' };
			}
			const e = italicEnd(s, i);
			return e > 0 ? { start: i, end: e, kind: 'Style', marks: 1, style: '*' } : null;
		}
		case '_': {
			for (const m of [3, 2, 1]) {
				if (s.slice(i, i + m) !== '_'.repeat(m)) continue;
				const e = plainStyleEnd(s, i, '_', m, true);
				if (e > 0) return { start: i, end: e, kind: 'Style', marks: m, style: '_' };
			}
			return null;
		}
		case '~': {
			if (s[i + 1] !== '~') return null;
			const e = plainStyleEnd(s, i, '~', 2, false);
			return e > 0 ? { start: i, end: e, kind: 'Style', marks: 2, style: '~' } : null;
		}
		case '=': {
			if (s[i + 1] !== '=') return null;
			const e = plainStyleEnd(s, i, '=', 2, true);
			return e > 0 ? { start: i, end: e, kind: 'Style', marks: 2, style: '=' } : null;
		}
		case '#': {
			const prev = s[i - 1];
			if (prev !== undefined && (isAsciiWord(prev) || prev === '#' || prev === '&' || prev === '/')) return null;
			let k = i + 1;
			while (k < n(s) && /[\p{L}\p{N}_-]/u.test(s[k])) k++;
			return k > i + 1 ? { start: i, end: k, kind: 'Style', marks: 0, style: '#' } : null;
		}
		default:
			return null;
	}
}

const n = (s: string) => s.length;

/** $formula$ or $$formula$$, read as Pandoc does so that prices and variables stay words. */
function mathAt(s: string, i: number): Piece | null {
	const scan = (from: number) => {
		let k = from;
		while (k < s.length && s[k] !== '$' && s[k] !== '\n') k += s[k] === '\\' ? 2 : 1;
		return k;
	};
	if (s[i + 1] === '$') {
		const k = scan(i + 2);
		if (s[k] === '$' && s[k + 1] === '$' && s.slice(i + 2, k).trim() !== '') return { start: i, end: k + 2, kind: 'Math', marks: 2 };
	}
	const prev = s[i - 1];
	if (prev !== undefined && (isLetterOrDigit(prev) || prev === '$')) return null;
	const next = s[i + 1];
	if (next === undefined || isSpace(next) || next === '$') return null;
	const k = scan(i + 1);
	if (s[k] !== '$' || isSpace(s[k - 1])) return null;
	const after = s[k + 1];
	if (after !== undefined && (isLetterOrDigit(after) || after === '$')) return null;
	return { start: i, end: k + 1, kind: 'Math', marks: 1 };
}

/** [words](address), ![words](address), and with [refs] "[words][id]", "[id]" and footnotes "[^1]". */
function linkAt(s: string, i: number, refs: References, image: boolean): Piece | null {
	const open = image ? i + 1 : i;
	const close = linkWordsEnd(s, open + 1);
	if (close >= 0) {
		const dest = linkDestination(s, close + 1);
		if (dest) return { start: i, end: dest.end, kind: 'Link', marks: 0, words: s.slice(open + 1, close), target: dest.target, image };
	}
	// footnotes and references only for what the note defines
	if (!image && s[open + 1] === '^' && refs.footnotes.size > 0) {
		const end = s.indexOf(']', open);
		if (end > open + 2 && s[end + 1] !== ':') {
			const id = s.slice(open + 2, end);
			if (!/\s/u.test(id) && refs.footnotes.has(referenceKey(id))) return { start: i, end: end + 1, kind: 'Footnote', marks: 0, words: id };
		}
	}
	if (close >= 0 && refs.links.size > 0) {
		const words = s.slice(open + 1, close);
		if (s[close + 1] === '[') {
			const end = s.indexOf(']', close + 2);
			const nl = s.indexOf('\n', close);
			if (end > 0 && (nl < 0 || end < nl)) {
				const id = s.slice(close + 2, end);
				const key = referenceKey(id === '' ? words : id);
				if (refs.links.has(key)) return { start: i, end: end + 1, kind: 'Reference', marks: 0, words, target: key, image };
			}
		}
		if (refs.links.has(referenceKey(words))) return { start: i, end: close + 1, kind: 'Reference', marks: 0, words, target: referenceKey(words), image };
	}
	return null;
}

/** "\]" in a link's words is "]". */
export function unescape(s: string): string {
	return s.replace(/\\([!-/:-@[-`{-~])/g, '$1');
}

function codeText(v: string, ticks: number): string {
	const inner = v.slice(ticks, v.length - ticks);
	return inner.length > 2 && inner.startsWith(' ') && inner.endsWith(' ') && inner.trim() !== '' ? inner.slice(1, -1) : inner;
}

function formulaText(v: string): string {
	const marks = v.startsWith('$$') ? 2 : 1;
	return v.slice(marks, v.length - marks).trim();
}

/** The pieces of a line as they are shown, with the [refs] of its note. */
export function inlineSegments(s: string, refs: References = NO_REFERENCES, depth = 0): Seg[] {
	if (depth > MAX_DEPTH) return [{ text: s }];
	const out: Seg[] = [];
	let last = 0;
	for (const p of inlinePieces(s, refs)) {
		if (p.start > last) out.push({ text: s.slice(last, p.start) });
		const v = s.slice(p.start, p.end);
		const styled = (marks: number, add: Partial<Seg>) => {
			for (const seg of inlineSegments(v.slice(marks, v.length - marks), refs, depth + 1)) {
				out.push({
					...seg,
					bold: seg.bold || add.bold,
					italic: seg.italic || add.italic,
					underline: seg.underline || add.underline,
					strike: seg.strike || add.strike,
					highlight: seg.highlight || add.highlight
				});
			}
		};
		switch (p.kind) {
			case 'Escape':
				out.push({ text: v.slice(1) });
				break;
			case 'Code':
				out.push({ text: codeText(v, p.marks), code: true });
				break;
			case 'Math':
				out.push({ text: formulaText(v), math: true });
				break;
			case 'Url':
				out.push({ text: v, link: webAddress(v) });
				break;
			case 'Footnote':
				out.push({ text: String(refs.footnotes.get(referenceKey(p.words!)) ?? v), footnote: true });
				break;
			case 'Reference': {
				const address = refs.links.get(p.target!);
				const words = unescape(p.words!) || 'image';
				for (const seg of inlineSegments(words, refs, depth + 1)) out.push({ ...seg, tag: false, link: address ? webAddress(address) : null });
				break;
			}
			case 'Link': {
				const address = webAddress(unescape(p.target!));
				if (v.startsWith('<')) {
					out.push({ text: p.words!, link: address });
					break;
				}
				const words = unescape(p.words!) || (p.image ? 'image' : p.target!.replace(/^<|>$/g, ''));
				for (const seg of inlineSegments(words, refs, depth + 1)) out.push({ ...seg, tag: false, link: address });
				break;
			}
			case 'Style':
				if (p.style === '#') out.push({ text: v, tag: true });
				else if (p.style === '*') styled(p.marks, { bold: p.marks >= 2, italic: p.marks !== 2 });
				else if (p.style === '_') styled(p.marks, p.marks === 3 ? { bold: true, underline: true } : p.marks === 2 ? { bold: true } : { underline: true });
				else if (p.style === '~') styled(2, { strike: true });
				else if (p.style === '=') styled(2, { highlight: true });
				break;
		}
		last = p.end;
	}
	if (last < s.length) out.push({ text: s.slice(last) });
	return out;
}

/** A line's words as they read, without Markdown marks: a link's words, a style's text, code as it is. */
export function inlinePlainText(s: string): string {
	return inlineSegments(s.replace(/\[\^[^\]\s]+]/g, ''))
		.map((x) => x.text)
		.join('');
}

/** Where [s] isn't prose (links, addresses, code, formulas, escaped marks), also inside a style. */
export function opaqueRanges(s: string, refs: References = NO_REFERENCES, offset = 0, depth = 0): [number, number][] {
	const out: [number, number][] = [];
	for (const p of inlinePieces(s, refs)) {
		if (p.kind !== 'Style') out.push([p.start + offset, p.end + offset]);
		else if (p.marks > 0 && depth < MAX_DEPTH) {
			out.push(...opaqueRanges(s.slice(p.start + p.marks, p.end - p.marks), refs, offset + p.start + p.marks, depth + 1));
		}
	}
	return out;
}
