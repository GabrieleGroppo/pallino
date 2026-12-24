import { imageLineRe } from './noteImages';
import { taskRefOf } from './noteTaskRefs';
import { bulletLineRe, fencesIn, headingEndRe, headingLineRe, isLinkDefinition, numberedLineRe, quoteLineRe, ruleLineRe, todoLineRe } from './markdownBlocks';
import { inlinePieces, NO_REFERENCES, unescape, webAddress, type References } from './markdownInline';

/*
 * A note's text as it looks while it is written, its Markdown rendered as it is typed (logic/notes/LiveMarkdown.kt):
 * headings big, **bold** bold, a link's words underlined, a to-do with its box. The text stays the one written; only
 * the way it is drawn changes. The marks that only say how words look ("**", "# ", a link's address) are out of sight,
 * and some are drawn as what they mean (a bullet's "•", a to-do's box, a quote's bar). On the lines with the cursor
 * every mark is there, faint, so that what is being written can be seen and changed: the editor decides which lines
 * those are (ui/notes/live.ts), these functions say what each line holds.
 *
 * A code block is a box of its lines, in the typewriter font, its fences out of sight.
 */

export type Look = 'bold' | 'italic' | 'code' | 'tag' | 'link' | 'quote' | 'done' | 'faint' | 'mark';

/** How a whole line looks. */
export type LineLook = 'h1' | 'h2' | 'h3' | 'h4' | 'rule' | 'quote' | 'todo';

/** From [from] to [to] (not included) of a line, its words look [look]. */
export interface Span {
	from: number;
	to: number;
	look: Look;
	/** A link's address, when it is one a click can open (webAddress): the preview's own. */
	href?: string | null;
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
	/** Each ">" of a quote, drawn as its line. */
	quotes: number[];
}

const commentRe = /<!--.*?(?:-->|$)/gu;

/**
 * Line [l] as it looks, with the links its note defines ([refs]). A quote has the styles of its words in it, and no
 * blocks: a "# " or a "- " there is of its words.
 */
export function liveLine(l: string, refs: References = NO_REFERENCES): LiveLine {
	const out: LiveLine = { look: null, marks: [], spans: [], bullet: null, todo: null, quotes: [] };
	if (l.trim() === '') return out;
	const style = (from: number, to: number, look: Look, href?: string | null) => {
		if (from < to) out.spans.push(href ? { from, to, look, href } : { from, to, look });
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
	const quote = quoteLineRe.exec(l);
	if (quote) {
		const marks = quote[1];
		const start = l.indexOf(marks);
		for (let i = 0; i < marks.length; i++) if (marks[i] === '>') out.quotes.push(start + i);
		out.look = 'quote';
		const rest = start + marks.length;
		if (rest < l.length) {
			style(rest, l.length, 'quote');
			inline(l.slice(rest), rest, refs, style, hide);
		}
		return out;
	}
	const heading = headingLineRe.exec(l);
	if (heading) {
		const depth = heading[1].length;
		out.look = depth === 1 ? 'h1' : depth === 2 ? 'h2' : depth === 3 ? 'h3' : 'h4';
		const words = heading[2];
		const first = l.length - words.length;
		hide(0, first);
		if (words === '') return out;
		// "## Title ##": the closing "#"s go too
		const close = headingEndRe.exec(words);
		const end = close ? close.index : words.length;
		hide(first + end, l.length);
		inline(words.slice(0, end), first, refs, style, hide);
		return out;
	}
	const todo = todoLineRe.exec(l);
	if (todo) {
		const done = todo[1].trim() !== '';
		out.look = 'todo';
		out.todo = { at: l.length - l.trimStart().length, done };
		const first = l.length - todo[2].length;
		if (done) style(first, l.length, 'done');
		inline(todo[2], first, refs, style, hide);
		return out;
	}
	const bullet = bulletLineRe.exec(l);
	if (bullet) out.bullet = l.length - l.trimStart().length;
	const words = bullet ? bullet[1] : (numberedLineRe.exec(l)?.[3] ?? l);
	inline(words, l.length - words.length, refs, style, hide);
	return out;
}

type Styler = (from: number, to: number, look: Look, href?: string | null) => void;
type Hider = (from: number, to: number) => void;

/** The words of a line, [s], at [at]: comments faint, and the rest's styles. */
function inline(s: string, at: number, refs: References, style: Styler, hide: Hider) {
	if (!s.includes('<!--')) return styles(s, at, refs, style, hide, 0);
	let last = 0;
	for (const c of s.matchAll(commentRe)) {
		styles(s.slice(last, c.index), at + last, refs, style, hide, 0);
		style(at + c.index!, at + c.index! + c[0].length, 'faint');
		last = c.index! + c[0].length;
	}
	styles(s.slice(last), at + last, refs, style, hide, 0);
}

/** The inline Markdown of [s], at [at]: styles inside styles and in a link's words. */
function styles(s: string, at: number, refs: References, style: Styler, hide: Hider, depth: number) {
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
			case 'Url':
				style(a, b, 'link', webAddress(v));
				break;
			case 'Reference': {
				const address = refs.links.get(p.target!);
				style(a, b, 'link', address ? webAddress(address) : null);
				break;
			}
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
				styles(words, a + 1, refs, style, hide, depth + 1);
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
				if (n >= 2) style(a + n, b - n, 'bold');
				if (n !== 2) style(a + n, b - n, 'italic');
				styles(v.slice(n, v.length - n), a + n, refs, style, hide, depth + 1);
				break;
			}
		}
	}
}

// ---------- the blocks ----------

/**
 * A code block among a note's lines: [from] to [to] (from 0, both included). One being written has its fence not
 * [closed] yet, and goes on to the end. [info] is its language.
 */
export interface LiveBlock {
	from: number;
	to: number;
	info: string;
	closed: boolean;
}

/** The code blocks of [lines], in order. */
export const liveBlocks = (lines: string[]): LiveBlock[] =>
	fencesIn(lines, true).map((f) => ({ from: f.open, to: Math.min(f.close, lines.length - 1), info: f.info, closed: f.close < lines.length }));

/** What a line that opens or closes a code block holds, or one that defines a link. */
const opensRe = /`{3}|~{3}|\]:/u;

/**
 * Whether the blocks and the links of a note are the same, on the same lines, once its line [before] is [after]: true
 * when neither has what makes one.
 */
export const keepsBlocks = (before: string, after: string): boolean => before === after || (!opensRe.test(before) && !opensRe.test(after));

/** The lines (from 0) that are of a block, not words: code, pictures, rules and tasks. */
export function blockLines(lines: string[]): Set<number> {
	const out = new Set<number>();
	for (const b of liveBlocks(lines)) for (let n = b.from; n <= b.to; n++) out.add(n);
	lines.forEach((l, n) => {
		if (l.length < 2000 && (imageLineRe.test(l) || ruleLineRe.test(l) || taskRefOf(l))) out.add(n);
	});
	return out;
}
