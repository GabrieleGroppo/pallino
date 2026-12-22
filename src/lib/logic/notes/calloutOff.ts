/*
 * A callout taken off: its words stay, as they are written, without the ">" of its lines and its "[!NOTE]". A title of
 * its own stays too, on its line. Pure.
 */

const headRe = /^( {0,3}>[ \t]?\[![\p{L}][\p{L}\p{N}_-]*\][+-]?[ \t]*)(.*)$/u;
const quotedRe = /^ {0,3}> ?/u;

/** The callout line [n] (from 0) of a note of [count] lines is in, its first line and its last; null when in none. */
export function calloutOf(line: (n: number) => string, count: number, n: number): { from: number; to: number } | null {
	let from = n;
	while (from >= 0 && quotedRe.test(line(from)) && !headRe.test(line(from))) from--;
	if (from < 0 || !headRe.test(line(from))) return null;
	let to = n;
	while (to + 1 < count && quotedRe.test(line(to + 1)) && !headRe.test(line(to + 1))) to++;
	return { from, to };
}

/** The callouts lines [first]..[last] are on. Only above the first one is their head looked for: it starts the others. */
export function calloutsOn(line: (n: number) => string, count: number, first: number, last: number): { from: number; to: number }[] {
	const out: { from: number; to: number }[] = [];
	for (let n = first; n <= last; n++) {
		const box = n === first || headRe.test(line(n)) ? calloutOf(line, count, n) : null;
		if (!box) continue;
		out.push(box);
		n = box.to;
	}
	return out;
}

/** What goes away from callout [text] (whole lines, its "[!NOTE]" on the first one), in pieces from its start. */
export function calloutMarks(text: string): { from: number; to: number }[] {
	const out: { from: number; to: number }[] = [];
	let at = 0;
	text.split('\n').forEach((line, i, all) => {
		const head = i === 0 ? headRe.exec(line) : null;
		// without a title its line goes with it
		const mark = head ? (head[2].trim() === '' ? line.length + (all.length > 1 ? 1 : 0) : head[1].length) : (quotedRe.exec(line)?.[0].length ?? 0);
		if (mark > 0) out.push({ from: at, to: at + mark });
		at += line.length + 1;
	});
	return out;
}
