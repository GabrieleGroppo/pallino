import { indentUnit } from '@codemirror/language';
import { EditorSelection, type ChangeSpec, type EditorState, type Line } from '@codemirror/state';
import type { EditorView } from '@codemirror/view';
import { fencedLines, fencesIn, type Fence } from '$lib/logic/notes/markdownBlocks';

/*
 * How far in a line starts, in a quote too: what is after its ">" goes in and out, and the ">" stay at the edge.
 * CodeMirror's own commands put the spaces before them.
 */

/** The ">"s a line of a quote starts with, one inside of the other. */
export const quotesRe = /^(?:[ \t]{0,3}>[ \t]?)*/;
/** The ">"s of the quote the cursor is in, past them; null in code, and out of one. */
export function quoteAt(state: EditorState): { line: Line; marks: string } | null {
	const { from } = state.selection.main;
	const line = state.doc.lineAt(from);
	const marks = quotesRe.exec(line.text.slice(0, 200))![0];
	if (marks === '' || from < line.from + marks.length) return null;
	return fencedLines(state.doc.toString(), true).has(line.number - 1) ? null : { line, marks };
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

/** The code block the cursor is in: between its fences, or on them too ([fences]). Null outside of one. */
export function fenceAround(state: EditorState, fences = false) {
	const pos = state.selection.main.from;
	const line = state.doc.lineAt(pos);
	const at = line.number - 1;
	const fence = fencesIn(state.doc.toString().split('\n'), true).find((f) => (fences ? f.open <= at && at <= f.close : f.open < at && at < f.close));
	if (!fence) return null;
	return {
		start: line.from,
		/** What is before the cursor on its line. */
		lead: line.text.slice(0, pos - line.from),
		/** The number of its last line: the fence that closes it, or the one before. */
		last: 1 + fence.close - (fences ? 0 : 1)
	};
}

/** Enter in a code block: a line as far in as the one left. */
export function lineInCode(view: EditorView): boolean {
	const { state } = view;
	const { main, ranges } = state.selection;
	if (state.readOnly || ranges.length !== 1) return false;
	const fence = fenceAround(state);
	if (!fence || state.doc.lineAt(main.to).number > fence.last) return false;
	// a line left with only its indentation is left empty
	const from = fence.lead.trim() === '' ? fence.start : main.from;
	const insert = `\n${/^[ \t]*/.exec(fence.lead)![0]}`;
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
	const lines = doc.toString().split('\n');
	const fences = fencesIn(lines, true);
	const changes: ChangeSpec[] = [];
	for (const n of numbers) {
		const { from, text } = doc.line(n);
		const code = fences.find((f) => f.open < n - 1 && n - 1 < f.close);
		const fence = fences.some((f) => f.open === n - 1 || f.close === n - 1);
		// a line of code can start with a ">" that is its own; it goes in and out in its block, and stays in it
		const marks = (code ? /^ */.exec(text.slice(0, code.indent)) : fence ? [''] : quotesRe.exec(text))![0].length;
		// a quote's ">" back at the edge
		const before = !code && marks > 0 ? /^[ \t]*/.exec(text)![0].length : 0;
		if (before > 0) changes.push({ from, to: from + before });
		const words = text.slice(marks);
		const step = code ? stepIn(lines, code) : state.facet(indentUnit);
		if (!more) {
			const out = words.startsWith('\t') ? 1 : /^ */.exec(words.slice(0, step === '\t' ? state.tabSize : step.length))![0].length;
			if (out > 0) changes.push({ from: from + marks, to: from + marks + out });
		} else if (words !== '' || numbers.size === 1) {
			const space = !code && text[marks - 1] === '>' ? ' ' : '';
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
