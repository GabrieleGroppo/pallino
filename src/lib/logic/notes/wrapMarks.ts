/*
 * A mark typed over selected words goes around them instead of in their place: "*" makes *words*, again **words**,
 * "_" _words_, "=" ==words==, "~" ~~words~~, "`" `words`, "$" $words$, "[" [words], "(" (words). The words stay
 * selected, so a second "*" makes them bold. Used by the note's editor (CodeMirror) and by Add's text fields.
 */

/** What a typed character puts before and after the selected words. */
export const WRAP_MARKS: Readonly<Record<string, readonly [string, string]>> = {
	'*': ['*', '*'],
	_: ['_', '_'],
	'=': ['==', '=='],
	'~': ['~~', '~~'],
	'`': ['`', '`'],
	$: ['$', '$'],
	'[': ['[', ']'],
	'(': ['(', ')']
};

/** What starts a line and isn't its words: a heading's "#", a quote's ">", a list's dot, number or letter, a to-do's box. */
const lineMarkRe = /^[ \t]*(?:>[ \t]?\[![\p{L}][\p{L}\p{N}_-]*\][+-]?[ \t]*|#{1,6}[ \t]+|(?:>[ \t]?)+|[-*+][ \t]+\[[ xX]\][ \t]+|[-*+][ \t]+|(?:\d+|[a-z])[.)][ \t]+)/u;

/**
 * Where the marks go for the selection [from, to) of [text]: one piece [start, end) for each line it covers, around
 * its words. A style ends at the end of a line, so a selection of three lines is three styled pieces; the spaces at
 * a piece's ends stay out of it ("**word **" isn't bold), and so does what starts a line ("- [ ] ", "> ", "## ").
 * Lines with no words are left alone.
 */
export function wrapPieces(text: string, from: number, to: number): [number, number][] {
	const pieces: [number, number][] = [];
	let lineStart = text.lastIndexOf('\n', from - 1) + 1;
	while (lineStart <= to) {
		const nl = text.indexOf('\n', lineStart);
		const lineEnd = nl < 0 ? text.length : nl;
		let start = Math.max(from, lineStart);
		let end = Math.min(to, lineEnd);
		const mark = lineMarkRe.exec(text.slice(lineStart, lineEnd));
		if (mark && start < lineStart + mark[0].length) start = lineStart + mark[0].length;
		while (start < end && /\s/u.test(text[start])) start++;
		while (end > start && /\s/u.test(text[end - 1])) end--;
		if (start < end) pieces.push([start, end]);
		if (nl < 0 || nl >= to) break;
		lineStart = nl + 1;
	}
	return pieces;
}

/**
 * [text] between [from] and [to] with [open] and [close] around each piece ([wrapPieces]), and where the words are in
 * it now: from the first piece's start to the last one's end, counted from [from]. Null when there are no words.
 */
export function wrapSelection(text: string, from: number, to: number, open: string, close: string): { replacement: string; start: number; end: number } | null {
	const pieces = wrapPieces(text, from, to);
	if (pieces.length === 0) return null;
	let replacement = '';
	let at = from;
	for (const [s, e] of pieces) {
		replacement += text.slice(at, s) + open + text.slice(s, e) + close;
		at = e;
	}
	replacement += text.slice(at, to);
	const start = pieces[0][0] - from + open.length;
	const end = pieces[pieces.length - 1][1] - from + open.length + (pieces.length - 1) * (open.length + close.length);
	return { replacement, start, end };
}
