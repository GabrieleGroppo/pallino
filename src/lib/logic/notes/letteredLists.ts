/*
 * Lists with letters, "a. " and "b) ", as an outline under a number has them. Markdown has none, so a line is an item
 * only when its list starts from "a", right above it at the same indent: "e. g." at the start of a line is words. In
 * other apps the letters stay written as they are. Pure.
 */

/** Its indent, its letter (up to "cz": "so." and "if." are words), what follows it ("." or ")"), the spaces after, its words. */
export const letterLineRe = /^([ \t]*)([a-c]?[a-z])([.)])(?:([ \t]+)(.*))?$/u;

/** 1 is "a", 26 "z", 27 "aa". */
export function letterOf(n: number): string {
	let out = '';
	for (let k = n; k > 0; k = Math.floor((k - 1) / 26)) out = String.fromCharCode(97 + ((k - 1) % 26)) + out;
	return out;
}

/** "a" is 1, "z" 26, "aa" 27. */
export function letterValue(letters: string): number {
	return [...letters].reduce((n, c) => n * 26 + c.charCodeAt(0) - 96, 0);
}

const widthOf = (indent: string) => [...indent].reduce((w, c) => w + (c === '\t' ? 4 : 1), 0);
const indentOf = (text: string) => /^[ \t]*/.exec(text)![0];

/** Whether line [at] (from 0) is an item of a list with letters: there is an "a" over it, or it is one. */
export function isLettered(line: (i: number) => string, at: number): boolean {
	const own = letterLineRe.exec(line(at));
	if (!own) return false;
	if (own[2] === 'a') return true;
	const width = widthOf(own[1]);
	for (let i = at - 1; i >= 0 && at - i <= 300; i--) {
		const text = line(i);
		// an empty line between two items, or what is of the one above (more indented)
		if (text.trim() === '' || widthOf(indentOf(text)) > width) continue;
		const m = letterLineRe.exec(text);
		if (!m || widthOf(m[1]) !== width || m[3] !== own[3]) return false;
		if (m[2] === 'a') return true;
	}
	return false;
}

/** The lines of [lines] that are items of a list with letters, read once from the first to the last. */
export function letteredLines(lines: readonly string[]): Set<number> {
	const out = new Set<number>();
	if (!lines.some((l) => /^[ \t]*a[.)](?:[ \t]|$)/.test(l))) return out;
	/** The lists open, by how far in they are: what follows their letters. */
	const open = new Map<number, string>();
	lines.forEach((text, i) => {
		if (text.trim() === '') return;
		const width = widthOf(indentOf(text));
		const m = letterLineRe.exec(text);
		const goesOn = m != null && (m[2] === 'a' || open.get(width) === m[3]);
		for (const w of [...open.keys()]) if (w > width || (w === width && !goesOn)) open.delete(w);
		if (!m || !goesOn) return;
		open.set(width, m[3]);
		out.add(i);
	});
	return out;
}
