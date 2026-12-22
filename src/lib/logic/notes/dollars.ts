/*
 * "$" while a formula is written: it closes itself. "$" puts "$|$", a second one "$$|$$", or on a line of its own a
 * formula's block; at the end of a formula it goes over the one that is there. Pure: a line and the cursor go in.
 */

/** What "$" does: a pair around the cursor, a step over the one after it, or the line made a formula's block. */
export type DollarTyped = 'pair' | 'over' | 'block';

const wordRe = /[\p{L}\p{N}]/u;

/** What is open at [at] of [line]: nothing, code, or a formula with its marks (1 or 2) and where it starts. */
function openAt(line: string, at: number): { kind: 'none' | 'code' | 'escape' } | { kind: 'math'; marks: 1 | 2; from: number } {
	let math: { marks: 1 | 2; from: number } | null = null;
	let i = 0;
	while (i < at) {
		const c = line[i];
		if (c === '\\') {
			if (i + 1 === at) return { kind: 'escape' };
			i += 2;
		} else if (c === '`' && !math) {
			const close = line.indexOf('`', i + 1);
			// also code being written, its "`" to come; one before a space is only a character
			if (close >= at || (close < 0 && !/\s/u.test(line[i + 1] ?? ''))) return { kind: 'code' };
			i = close < 0 ? i + 1 : close + 1;
		} else if (c === '$') {
			const two = line[i + 1] === '$' && i + 1 < at;
			if (!math) {
				math = { marks: two ? 2 : 1, from: i };
				i += two ? 2 : 1;
			} else if (math.marks === 1 || two) {
				i += math.marks;
				math = null;
			} else i++;
		} else i++;
	}
	return math ? { kind: 'math', ...math } : { kind: 'none' };
}

/** What "$" typed at [at] of [line] does; null when it is only a "$". Not for the lines of code and formulas' blocks. */
export function dollarTyped(line: string, at: number): DollarTyped | null {
	const open = openAt(line, at);
	if (open.kind === 'code' || open.kind === 'escape') return null;
	const before = line[at - 1];
	const next = line[at];
	if (open.kind === 'math') {
		if (next === '$') {
			if (open.marks === 1 && open.from === at - 1 && line[at + 1] !== '$') return line.trim() === '$$' ? 'block' : 'pair';
			return 'over';
		}
		// "costs $5 and $": a "$" after a space can't close, so it opens; any other closes what was opened by hand
		if (open.marks === 2 || before === undefined || !/\s/u.test(before)) return null;
	}
	// before a word it is put around it by hand; after one ("US$") it opens nothing
	if (next !== undefined && (next === '$' || next === '\\' || wordRe.test(next))) return null;
	if (before !== undefined && (before === '$' || wordRe.test(before))) return null;
	return 'pair';
}

/** Whether the cursor is in a pair with nothing in it yet ("$|$"), that Backspace takes away whole. */
export function emptyDollars(line: string, at: number): boolean {
	if (line[at - 1] !== '$' || line[at] !== '$') return false;
	const open = openAt(line, at);
	return open.kind === 'math' && open.from === at - open.marks && (open.marks === 1 || line[at + 1] === '$');
}

const priceRe = /(?:^|[^$\\])\$\d+(?:[.,]\d+)*[.,;:!?)]*$/u;

/**
 * Whether what is before the cursor is an amount ("$5"), the "$" put for it after the cursor: a space or a new line
 * there says it is no formula, and the "$" goes. One that was a formula after all ("$2 + 3$") is closed by hand.
 */
export function priceDollar(line: string, at: number): boolean {
	return line[at] === '$' && line[at + 1] !== '$' && priceRe.test(line.slice(0, at));
}
