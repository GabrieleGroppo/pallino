import { indentUnit } from '@codemirror/language';
import { EditorSelection, type ChangeSpec, type EditorState, type Line, type Text } from '@codemirror/state';
import type { EditorView } from '@codemirror/view';
import { calloutOf } from '$lib/logic/notes/calloutOff';
import { calloutHeadRe } from '$lib/logic/notes/format';
import { fencedLines, fencesIn, type Fence } from '$lib/logic/notes/markdownBlocks';

/*
 * How far in a line starts, in the blocks that are in a quote or a callout too: what is after their ">" goes in and out,
 * and the ">" stay at the edge. CodeMirror's own commands put the spaces before them.
 */

/** The ">"s a line of a quote starts with, one inside of the other. */
export const quotesRe = /^(?:[ \t]{0,3}>[ \t]?)*/;
/** The first one alone. A tab just after it is the line's own: code is that far in. */
const quoteRe = /^ {0,3}> ?/;

/** The lines of the callout line [n] is in, without their ">", and its first line's number. A quote has no blocks in it. */
function calloutAround(doc: Text, n: number): { first: number; lines: string[] } | null {
	const box = calloutOf((i) => doc.line(i + 1).text, doc.lines, n - 1);
	if (!box) return null;
	const lines: string[] = [];
	for (let i = box.from; i <= box.to; i++) lines.push(doc.line(i + 1).text.replace(quoteRe, ''));
	return { first: box.from + 1, lines };
}

/** Whether line [n] is of a code block or a formula of the callout it is in. */
export function blockInCallout(doc: Text, n: number): boolean {
	const box = calloutAround(doc, n);
	return box != null && fencesIn(box.lines, true).some((f) => f.open <= n - box.first && n - box.first <= f.close);
}

/** The ">"s of the quote the cursor is in, past them; null in a callout, in code, and out of one. */
export function quoteAt(state: EditorState): { line: Line; marks: string } | null {
	const { from } = state.selection.main;
	const line = state.doc.lineAt(from);
	const marks = quotesRe.exec(line.text.slice(0, 200))![0];
	if (marks === '' || from < line.from + marks.length) return null;
	const n = line.number - 1;
	const whole = (i: number) => state.doc.line(i + 1).text;
	return calloutOf(whole, state.doc.lines, n) || fencedLines(state.doc.toString(), true).has(n) ? null : { line, marks };
}

/** The ">"s a new line of the quote starts with. */
export const quoteMarks = (marks: string) => '> '.repeat(marks.split('>').length - 1);

/**
 * Enter in a quote: its paragraph goes on, a line with its ">". On its second empty line it ends there, with an empty
 * line between it and what comes next, that would be read as its own. With Shift it always goes on.
 */
export function lineInQuote(view: EditorView, ends = true): boolean {
	const { state } = view;
	const { main, ranges } = state.selection;
	if (state.readOnly || ranges.length !== 1) return false;
	const quote = quoteAt(state);
	if (!quote) return false;
	const { line, marks } = quote;
	const isEmpty = (text: string) => quotesRe.exec(text)![0] !== '' && text.replace(quotesRe, '').trim() === '';
	const above = line.number > 1 ? state.doc.line(line.number - 1) : null;
	const over = ends && main.empty && isEmpty(line.text) && above != null && isEmpty(above.text);
	// the space the line is cut at doesn't start the next one
	const to = main.to + /^ */.exec(state.sliceDoc(main.to, state.doc.lineAt(main.to).to))![0].length;
	const insert = `\n${over ? '' : quoteMarks(marks)}`;
	const from = over ? above.from : main.from;
	view.dispatch({
		changes: { from, to: over ? line.to : to, insert }, selection: { anchor: from + insert.length },
		scrollIntoView: true, userEvent: 'input'
	});
	return true;
}

/** The code block or the formula the cursor is in: between its fences, or on them too ([fences]). Null outside of one. */
export function fenceAround(state: EditorState, fences = false) {
	const pos = state.selection.main.from;
	const line = state.doc.lineAt(pos);
	const quote = calloutAround(state.doc, line.number);
	const first = quote?.first ?? 1;
	const at = line.number - first;
	const fence = fencesIn(quote?.lines ?? state.doc.toString().split('\n'), true).find((f) => (fences ? f.open <= at && at <= f.close : f.open < at && at < f.close));
	if (!fence) return null;
	const own = quote ? quoteRe.exec(line.text)![0].length : 0;
	return {
		code: !fence.math,
		quoted: quote != null,
		/** Where the line's words start, after the ">" of the quote or the callout it is in. */
		start: line.from + own,
		/** What is before the cursor on its line, from there. */
		lead: line.text.slice(own, Math.max(own, pos - line.from)),
		/** The number of its last line: the fence that closes it, or the one before. */
		last: first + fence.close - (fences ? 0 : 1)
	};
}

/** Enter in a code block or a formula: a line as far in as the one left, in the quote or the callout the block is in. */
export function lineInCode(view: EditorView): boolean {
	const { state } = view;
	const { main, ranges } = state.selection;
	if (state.readOnly || ranges.length !== 1) return false;
	// on its fences too in a quote, that CodeMirror's own command would leave
	const fence = fenceAround(state) ?? fenceAround(state, true);
	if (!fence || main.from < fence.start || state.doc.lineAt(main.to).number > fence.last) return false;
	// a line left with only its indentation is left empty
	const from = fence.lead.trim() === '' ? fence.start : main.from;
	const insert = `\n${fence.quoted ? '> ' : ''}${/^[ \t]*/.exec(fence.lead)![0]}`;
	view.dispatch({
		changes: { from, to: main.to, insert }, selection: { anchor: from + insert.length },
		scrollIntoView: true, userEvent: 'input'
	});
	return true;
}

/** The languages a tab isn't written in, or isn't by habit: the spaces of a step. */
const SPACES: Record<string, number> = { python: 4, py: 4, yaml: 2, yml: 2, haskell: 4, hs: 4 };

/** One step in, in code block [f] of [lines]: as its first line further in than the fence has it; a tab in a new one. */
function stepIn(lines: string[], f: Fence): string {
	for (let i = f.open + 1; i < f.close && i < lines.length; i++) {
		const space = /^[ \t]*(?=\S)/.exec(lines[i].slice(f.indent))?.[0];
		if (!space) continue;
		if (space.startsWith('\t')) return '\t';
		if (space.length > 1 && space.length <= 8 && !space.includes('\t')) return space;
	}
	// a block that is itself further in, under an item, is there by spaces
	const spaces = SPACES[f.info.toLowerCase()] ?? (f.indent > 0 ? 4 : 0);
	return spaces ? ' '.repeat(spaces) : '\t';
}

/** Tab and Shift Tab, on each line selected: further in, or further out. */
export function indentLines(view: EditorView, more: boolean): boolean {
	const { state } = view;
	const { doc } = state;
	if (state.readOnly) return false;
	const numbers = new Set<number>();
	for (const { from, to } of state.selection.ranges) {
		const first = doc.lineAt(from).number;
		const last = doc.lineAt(to).number;
		for (let n = first; n <= last; n++) if (n === first || to > doc.line(n).from) numbers.add(n);
	}
	interface Around { first: number; lines: string[]; fences: Fence[] }
	const whole: Around = { first: 1, lines: doc.toString().split('\n'), fences: [] };
	whole.fences = fencesIn(whole.lines, true);
	const fenceOf = (at: Around, n: number) => at.fences.find((f) => f.open <= n - at.first && n - at.first <= f.close);
	let quote: Around | null = null;
	const changes: ChangeSpec[] = [];
	for (const n of numbers) {
		const { from, text } = doc.line(n);
		let marks = 0;
		// a line of code can start with a ">" that is its own
		let at = whole;
		let fence = fenceOf(whole, n);
		if (!fence && quoteRe.test(text)) {
			if (!quote || n >= quote.first + quote.lines.length) {
				const around = calloutAround(state.doc, n) ?? { first: n, lines: [text] };
				quote = { ...around, fences: fencesIn(around.lines, true) };
			}
			at = quote;
			// a line of a quote alone could look like the start of code
			fence = quote.lines.length > 1 ? fenceOf(quote, n) : undefined;
			marks = (fence ? quoteRe : quotesRe).exec(text)![0].length;
			// its ">" back at the edge
			const before = /^[ \t]*/.exec(text)![0].length;
			if (before > 0) changes.push({ from, to: from + before });
			// the kind of a callout, "[!NOTE]", is where it has to be
			if (calloutHeadRe.test(text)) continue;
		}
		const code = fence && !fence.math && fence.open < n - at.first && n - at.first < fence.close;
		// code goes in and out in its block, and stays in it
		if (code) marks += /^ */.exec(text.slice(marks, marks + fence!.indent))![0].length;
		const words = text.slice(marks);
		const step = code ? stepIn(at.lines, fence!) : state.facet(indentUnit);
		if (!more) {
			const out = words.startsWith('\t') ? 1 : /^ */.exec(words.slice(0, step === '\t' ? state.tabSize : step.length))![0].length;
			if (out > 0) changes.push({ from: from + marks, to: from + marks + out });
		} else if (words !== '' || numbers.size === 1) {
			const space = text[marks - 1] === '>' ? ' ' : '';
			changes.push({ from: from + marks, insert: space + step });
		}
	}
	const set = state.changes(changes);
	view.dispatch({
		changes: set,
		selection: EditorSelection.create(state.selection.ranges.map((r) => EditorSelection.range(set.mapPos(r.anchor, 1), set.mapPos(r.head, 1))), state.selection.mainIndex),
		userEvent: more ? 'input.indent' : 'delete.dedent'
	});
	return true;
}
