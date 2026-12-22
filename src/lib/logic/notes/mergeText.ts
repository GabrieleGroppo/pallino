/*
 * Two texts that started from the same one, joined: what was written here and what came meanwhile from elsewhere
 * (another tab, the account), as Git joins two branches. Line by line first; on the lines both changed, word by word;
 * where both changed the same words, both texts stay, one after the other: nothing written is ever lost. Pure.
 */

/** [from]..[to] (not included) of the old pieces replaced by [insert]. */
interface Hunk {
	from: number;
	to: number;
	insert: string[];
}

/** Beyond this many differences a part is taken as changed whole: the work grows with their square. */
const MOST_CHANGES = 1500;

/** What turns [a] into [b], in order (Myers' algorithm on what is between their common start and end). */
export function hunks(a: string[], b: string[]): Hunk[] {
	let start = 0;
	while (start < a.length && start < b.length && a[start] === b[start]) start++;
	let endA = a.length;
	let endB = b.length;
	while (endA > start && endB > start && a[endA - 1] === b[endB - 1]) {
		endA--;
		endB--;
	}
	if (start === endA && start === endB) return [];
	const whole = [{ from: start, to: endA, insert: b.slice(start, endB) }];
	const n = endA - start;
	const m = endB - start;
	if (n === 0 || m === 0) return whole;

	// the furthest place reached on each diagonal, for each number of differences
	const most = Math.min(n + m, MOST_CHANGES);
	const reach = new Int32Array(2 * most + 3);
	const mid = most + 1;
	const trace: Int32Array[] = [];
	let found = -1;
	for (let d = 0; d <= most && found < 0; d++) {
		for (let k = -d; k <= d; k += 2) {
			let x = k === -d || (k !== d && reach[mid + k - 1] < reach[mid + k + 1]) ? reach[mid + k + 1] : reach[mid + k - 1] + 1;
			while (x < n && x - k < m && a[start + x] === b[start + x - k]) x++;
			reach[mid + k] = x;
			if (x >= n && x - k >= m) {
				found = d;
				break;
			}
		}
		trace.push(reach.slice(mid - d - 1, mid + d + 2));
	}
	if (found < 0) return whole;

	// back from the end: each step is a piece taken out or put in; those that touch are one change
	const out: Hunk[] = [];
	let x = n;
	let y = m;
	for (let d = found; d > 0; d--) {
		const before = trace[d - 1];
		const at = (k: number) => before[k + d];
		const k = x - y;
		const down = k === -d || (k !== d && at(k - 1) < at(k + 1));
		const px = down ? at(k + 1) : at(k - 1);
		const py = px - (down ? k + 1 : k - 1);
		const from = start + px;
		const to = down ? from : from + 1;
		const insert = down ? [b[start + py]] : [];
		const next = out[0];
		if (next && next.from === to) {
			next.from = from;
			next.insert.unshift(...insert);
		} else out.unshift({ from, to, insert });
		x = px;
		y = py;
	}
	return out;
}

/** What [side]'s changes make of the old pieces [from]..[to]. */
function rewritten(base: string[], side: Hunk[], from: number, to: number): string[] {
	const out: string[] = [];
	let at = from;
	for (const h of side) {
		out.push(...base.slice(at, h.from), ...h.insert);
		at = h.to;
	}
	out.push(...base.slice(at, to));
	return out;
}

/** The old text's [pieces], as each side has them now; null when [both] can't tell for a part both changed. */
function join(
	base: string[],
	mine: string[],
	theirs: string[],
	both: (base: string[], mine: string[], theirs: string[]) => string[] | null
): string[] | null {
	const m = hunks(base, mine);
	const t = hunks(base, theirs);
	const out: string[] = [];
	let at = 0;
	let i = 0;
	let j = 0;
	while (i < m.length || j < t.length) {
		// the next part changed, with every change of either side that is over it
		const from = Math.min(m[i]?.from ?? Infinity, t[j]?.from ?? Infinity);
		let to = from;
		const ours: Hunk[] = [];
		const others: Hunk[] = [];
		const over = (h: Hunk | undefined, group: Hunk[], facing: Hunk[]) => {
			if (!h) return false;
			if (group.length + facing.length === 0) return h.from === from;
			// inside what is taken out or rewritten, or both putting something in at the same place
			return h.from < to || (h.from === to && h.from === h.to && facing.some((f) => f.from === f.to && f.from === h.from));
		};
		for (let more = true; more; ) {
			more = false;
			if (over(m[i], ours, others)) {
				to = Math.max(to, m[i].to);
				ours.push(m[i++]);
				more = true;
			}
			if (over(t[j], others, ours)) {
				to = Math.max(to, t[j].to);
				others.push(t[j++]);
				more = true;
			}
		}
		out.push(...base.slice(at, from));
		at = to;
		if (others.length === 0) out.push(...rewritten(base, ours, from, to));
		else if (ours.length === 0) out.push(...rewritten(base, others, from, to));
		else {
			const joined = both(base.slice(from, to), rewritten(base, ours, from, to), rewritten(base, others, from, to));
			if (!joined) return null;
			out.push(...joined);
		}
	}
	out.push(...base.slice(at));
	return out;
}

/** Both the same; or one that goes on from the other (the same words, seen a moment earlier): the longer. */
function longer(mine: string[], theirs: string[], between: string): string[] | null {
	const m = mine.join(between);
	const t = theirs.join(between);
	return m.startsWith(t) ? mine : t.startsWith(m) ? theirs : null;
}

const wordRe = /[\p{L}\p{N}\p{M}_]+|\s|[^\p{L}\p{N}\p{M}_\s]/gu;
const wordsOf = (lines: string[]) => lines.join('\n').match(wordRe) ?? [];
const blank = (lines: string[]) => lines.every((l) => l.trim() === '');
const lengthOf = (words: string[]) => words.reduce((n, w) => n + w.trim().length, 0);

/** Whether [words] are still those of [base], changed here and there, and not others written in their place. */
function stillThose(base: string[], words: string[]): boolean {
	const gone = hunks(base, words).reduce((n, h) => n + lengthOf(base.slice(h.from, h.to)), 0);
	return gone * 2 <= lengthOf(base);
}

/** Lines both changed: word by word when they are still those lines; else, or on the same words, theirs and then mine. */
function bothLines(base: string[], mine: string[], theirs: string[]): string[] {
	// taken out by one and changed by the other, what is changed stays
	if (!blank(base) && blank(mine)) return theirs;
	if (!blank(base) && blank(theirs)) return mine;
	const one = longer(mine, theirs, '\n');
	if (one) return one;
	const both = [...theirs, ...mine];
	if (blank(base)) return both;
	const b = wordsOf(base);
	const m = wordsOf(mine);
	const t = wordsOf(theirs);
	if (!stillThose(b, m) || !stillThose(b, t)) return both;
	const words = join(b, m, t, (old, x, y) => longer(x, y, '') ?? (old.length === 0 ? [...y, ...x] : null));
	return words ? words.join('').split('\n') : both;
}

/**
 * [mine] and [theirs], both written from [base], as one text with what each changed. Where both wrote in the same place
 * theirs comes first, then mine.
 */
export function mergeText(base: string, mine: string, theirs: string): string {
	if (mine === theirs || theirs === base) return mine;
	if (mine === base) return theirs;
	// the editor writes "\n" alone, whatever the text came with
	const lines = (text: string) => text.split(/\r\n?|\n/);
	return join(lines(base), lines(mine), lines(theirs), bothLines)!.join('\n');
}

/** What changes in [current] to make it [next], line by line: the text between two changes, and a cursor in it, stays. */
export function textChanges(current: string, next: string): { from: number; to: number; insert: string }[] {
	if (current === next) return [];
	const a = current.split('\n');
	const b = next.split('\n');
	const out: { from: number; to: number; insert: string }[] = [];
	let at = 0;
	let line = 0;
	for (const h of hunks(a, b)) {
		for (; line < h.from; line++) at += a[line].length + 1;
		const old = a.slice(h.from, h.to).join('\n');
		const now = h.insert.join('\n');
		let from = at;
		for (; line < h.to; line++) at += a[line].length + 1;
		if (h.from === h.to || h.insert.length === 0) {
			// lines put in or taken out, each with its line break: the one before them at the end of the text
			const end = h.from + (h.to - h.from) === a.length;
			if (h.from === h.to) out.push(end ? { from: current.length, to: current.length, insert: '\n' + now } : { from, to: from, insert: now + '\n' });
			else out.push(end ? { from: Math.max(0, from - 1), to: current.length, insert: '' } : { from, to: at, insert: '' });
			continue;
		}
		// only what differs in them
		let to = from + old.length;
		let start = 0;
		while (start < old.length && start < now.length && old.charCodeAt(start) === now.charCodeAt(start)) start++;
		let end = 0;
		while (end < old.length - start && end < now.length - start && old.charCodeAt(old.length - 1 - end) === now.charCodeAt(now.length - 1 - end)) end++;
		from += start;
		to -= end;
		out.push({ from, to, insert: now.slice(start, now.length - end) });
	}
	return out;
}
