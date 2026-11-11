/*
 * The excerpt a search result shows under a note's title: the line where a searched word is first found, cut around
 * it, with every searched word in it marked. It is worked out in the database's worker, where the text is, for the
 * few notes a search shows.
 */

/** A piece of a note's text, and where the searched words are in it ([start, end) pairs, in order). */
export interface Snippet {
	text: string;
	marks: [number, number][];
}

/** How many characters an excerpt shows at most, and how many of them come before the word found. */
const WIDTH = 140;
const BEFORE = 40;

/** A line's Markdown mark, which an excerpt from the line's start leaves out: "## ", "- [ ] ", "> ", "1. ". */
const LINE_MARK = /^[ \t]*(?:#{1,6}[ \t]+|>[ \t]?|[-*+][ \t]+(?:\[[ xX]\][ \t]+)?|\d{1,9}[.)][ \t]+)/u;

/**
 * Where the first of [words] (already in lower case) is in [body]: its line, about [WIDTH] characters of it around
 * the word, "…" where it is cut. null when no word is in the text (it was found in the title or a tag).
 */
export function snippet(body: string, words: string[]): Snippet | null {
	const wanted = words.filter((w) => w !== '');
	if (wanted.length === 0) return null;
	let lower = body.toLowerCase();
	// a letter whose lower case is longer ("İ") would move every position after it: the excerpt is then in lower case
	const text = lower.length === body.length ? body : lower;
	if (text !== body) lower = text;
	let at = -1;
	let length = 0;
	for (const w of wanted) {
		const i = lower.indexOf(w);
		if (i >= 0 && (at < 0 || i < at)) {
			at = i;
			length = w.length;
		}
	}
	if (at < 0) return null;
	const lineStart = text.lastIndexOf('\n', at - 1) + 1;
	const next = text.indexOf('\n', at + length);
	const lineEnd = next < 0 ? text.length : next;
	let start = Math.max(lineStart, at - BEFORE);
	/** Where the line's words start: after its Markdown mark, which is left out without a "…". */
	let from = lineStart;
	if (start === lineStart) {
		const mark = LINE_MARK.exec(text.slice(lineStart, Math.min(lineEnd, at)));
		if (mark) start = from = lineStart + mark[0].length;
	} else {
		// from the start of a word, when one starts a little later
		const space = text.slice(start, at).search(/\s/u);
		if (space >= 0 && space < 15) start += space + 1;
	}
	let end = Math.min(lineEnd, Math.max(start + WIDTH, at + length));
	if (end < lineEnd) {
		const space = text.slice(at + length, end).search(/\s\S*$/u);
		if (space >= 0) end = at + length + space;
	}
	const head = start > from ? '…' : '';
	const tail = end < lineEnd ? '…' : '';
	const piece = text.slice(start, end).replace(/\t/g, ' ');
	const pieceLower = lower.slice(start, end);
	const marks: [number, number][] = [];
	for (const w of wanted) {
		for (let i = pieceLower.indexOf(w); i >= 0; i = pieceLower.indexOf(w, i + w.length)) marks.push([head.length + i, head.length + i + w.length]);
	}
	marks.sort((a, b) => a[0] - b[0] || b[1] - a[1]);
	// overlapping marks ("bud" in "budget") become one
	const merged: [number, number][] = [];
	for (const m of marks) {
		const last = merged[merged.length - 1];
		if (last && m[0] <= last[1]) last[1] = Math.max(last[1], m[1]);
		else merged.push([m[0], m[1]]);
	}
	return { text: head + piece + tail, marks: merged };
}

/** [s]'s pieces, each marked or not, to draw it. */
export function snippetPieces(s: Snippet): { text: string; marked: boolean }[] {
	const out: { text: string; marked: boolean }[] = [];
	let at = 0;
	for (const [a, b] of s.marks) {
		if (a > at) out.push({ text: s.text.slice(at, a), marked: false });
		out.push({ text: s.text.slice(a, b), marked: true });
		at = b;
	}
	if (at < s.text.length) out.push({ text: s.text.slice(at), marked: false });
	return out;
}
