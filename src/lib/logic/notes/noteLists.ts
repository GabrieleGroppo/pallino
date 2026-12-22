import { fencedLines, ruleLineRe } from './markdownBlocks';
import { toggleTodoLine } from './NoteLanguage';
import { imageLineRe, withoutImages } from './noteImages';
import { indentWidth } from './pictureIndent';
import { letteredLines, letterOf, letterValue } from './letteredLists';

/*
 * The lists written in a note (logic/notes/NoteLists.kt): what the button beside a list opens in its panel, to tick its
 * items, move them by their handle with the ones under them, and untick them all.
 */

/**
 * One item of a [NoteList]: its [lines] as they are written (the item's, then those that go on with its words), from
 * line [line] of the note; its [depth], 0 for the list's own items, 1 for one under an item, and so on.
 */
export interface NoteListItem {
	readonly line: number;
	readonly depth: number;
	readonly lines: readonly string[];
}

/**
 * A list written in a note: lines one after the other that are its items ("- milk", "1. milk", "- [ ] milk"), each
 * with the items under it and the lines that go on with its words (indented, not items themselves). A blank line, a
 * line that is not an item, or a code block ends it. [items] are in the order they are written; [start] and [end]
 * (not included) are where it is in the text, without the line break after it.
 *
 * [markStart]: where the line right above it starts when that line is [DONE_LAST], which keeps its ticked items at the
 * bottom (null without it). A comment, it isn't seen in the preview, nor by GitHub, Obsidian or older Pallinos.
 */
export interface NoteList {
	readonly start: number;
	readonly end: number;
	readonly firstLine: number;
	readonly items: readonly NoteListItem[];
	readonly markStart: number | null;
}

/** Its ticked items go to the bottom by themselves ([DONE_LAST] above it). */
export function isDoneLast(list: NoteList): boolean {
	return list.markStart != null;
}

/**
 * An item's line: its indent, its mark ("-", "*", "+", "1." or "1)"), then a space and maybe a box ("[ ]", "[x]"),
 * then its words. A mark alone at the end of the line is an item with nothing written yet. A letter ("a.") is a mark
 * too, in a list that starts from "a" (letteredLists.ts): [letterItemRe] reads a line known to be of one.
 */
const itemRe = /^([ \t]*)([-*+]|\d{1,9}[.)])(?:([ \t]+)(\[[ xX]\](?=\s|$))?(.*))?$/;
const letterItemRe = /^([ \t]*)([a-c]?[a-z][.)])(?:([ \t]+)(\[[ xX]\](?=\s|$))?(.*))?$/;

interface Parts {
	indent: string;
	mark: string;
	space: string;
	tick: string;
	words: string;
}

function partsOf(line: string): Parts | null {
	const m = itemRe.exec(line) ?? letterItemRe.exec(line);
	return m ? { indent: m[1], mark: m[2], space: m[3] ?? '', tick: m[4] ?? '', words: m[5] ?? '' } : null;
}

/** Enter on an empty item leaves its enclosing quote or callout intact. [lettered]: it is of a list with letters. */
export function emptyItemStart(line: string, lettered = false): number | null {
	const start = /^(?: {0,3}>[ \t]?)+/.exec(line)?.[0].length ?? 0;
	const words = line.slice(start);
	const item = lettered || itemRe.test(words) ? partsOf(words) : null;
	return item && !item.words.trim() ? start : null;
}

/** It has a box. */
export function isTodo(item: NoteListItem): boolean {
	return (partsOf(item.lines[0])?.tick ?? '') !== '';
}

/** Its box is ticked. */
export function isDone(item: NoteListItem): boolean {
	const t = partsOf(item.lines[0])?.tick ?? '';
	return t.includes('x') || t.includes('X');
}

/** Its number, for a numbered item ("3." is 3, "c." too), else null. */
export function numberOf(item: NoteListItem): number | null {
	const mark = partsOf(item.lines[0])?.mark;
	if (!mark || /^[-*+]/.test(mark)) return null;
	return /^\d/.test(mark) ? Number(mark.slice(0, -1)) : letterValue(mark.slice(0, -1));
}

/** The number or the letter it shows ("3.", "c."), null for a bullet. */
export function counterOf(item: NoteListItem): string | null {
	const n = numberOf(item);
	return n == null ? null : `${/^\d/.test(partsOf(item.lines[0])!.mark) ? n : letterOf(n)}.`;
}

/** Its words, without its mark and box: what it says. */
export function wordsOf(item: NoteListItem): string {
	return partsOf(item.lines[0])?.words.trim() ?? '';
}

/** Its words with those of the lines that go on with them, on one line: what its panel shows. A picture is its caption. */
export function allWordsOf(item: NoteListItem): string {
	return [wordsOf(item), ...item.lines.slice(1).map((l) => withoutImages(l).trim())].filter(Boolean).join(' ');
}

/** The to-dos among the items of [list], at any depth. */
export function todosOf(list: { items: readonly NoteListItem[] }): number {
	return list.items.filter(isTodo).length;
}

/** How many of them are ticked. */
export function doneOf(list: { items: readonly NoteListItem[] }): number {
	return list.items.filter(isDone).length;
}

/** Its lines, as they are written. */
export function linesOf(list: { items: readonly NoteListItem[] }): string[] {
	return list.items.flatMap((it) => it.lines);
}

/** The same item with its box ticked or not; one without a box stays as it is. */
export function ticked(item: NoteListItem, tick: boolean): NoteListItem {
	const p = partsOf(item.lines[0]);
	if (!p || p.tick === '') return item;
	const at = p.indent.length + p.mark.length + p.space.length;
	const first = item.lines[0].slice(0, at) + (tick ? '[x]' : '[ ]') + item.lines[0].slice(at + 3);
	return { ...item, lines: [first, ...item.lines.slice(1)] };
}

/** The same item with the number [n] ("3." becomes "n."); one without a number stays as it is. */
function numbered(item: NoteListItem, n: number): NoteListItem {
	const p = partsOf(item.lines[0]);
	if (!p || numberOf(item) == null) return item;
	const at = p.indent.length;
	const first = item.lines[0].slice(0, at) + (/^\d/.test(p.mark) ? n : letterOf(n)) + p.mark.at(-1) + item.lines[0].slice(at + p.mark.length);
	return { ...item, lines: [first, ...item.lines.slice(1)] };
}

/** What kind of mark an item's line has: its bullet ('-', '*', '+'), or for a number or a letter what follows it too. */
function markKind(line: string): string {
	return partsOf(line)!.mark.replace(/^\d+/, '1').replace(/^[a-z]+/, 'a');
}

function isItem(line: string): boolean {
	return itemRe.test(line) && !ruleLineRe.test(line);
}

/** The lists written in [text], in the order they come. */
export function noteLists(text: string): NoteList[] {
	const lines = text.split('\n');
	const fenced = text.includes('```') || text.includes('~~~') || text.includes('$$') ? fencedLines(text) : new Set<number>();
	const out: NoteList[] = [];
	const letters = letteredLines(lines);
	const itemAt = (n: number) => letters.has(n) || isItem(lines[n]);
	// where each line starts in the text
	const starts = new Array<number>(lines.length).fill(0);
	for (let i = 1; i < lines.length; i++) starts[i] = starts[i - 1] + lines[i - 1].length + 1;
	let i = 0;
	while (i < lines.length) {
		if (fenced.has(i) || !itemAt(i)) {
			i++;
			continue;
		}
		const first = i;
		const items: NoteListItem[] = [];
		// the indents of the items the next one can be under, the deepest last
		const open: number[] = [];
		while (i < lines.length && !fenced.has(i)) {
			const line = lines[i];
			if (itemAt(i)) {
				const indent = indentWidth(line);
				while (open.length > 0 && open[open.length - 1] >= indent) open.pop();
				// under the first item of the list, nothing is less deep than the list itself
				const depth = items.length === 0 ? 0 : open.length;
				// another mark at the list's own depth ("-" after "*", "1." after "-"): another list, as in CommonMark
				if (depth === 0 && items.length > 0 && markKind(line) !== markKind(items[0].lines[0])) break;
				open.push(indent);
				items.push({ line: i, depth, lines: [line] });
				i++;
			} else if (line.trim() !== '' && items.length > 0 && indentWidth(line) > indentWidth(items[imageLineRe.test(line) ? 0 : items.length - 1].lines[0])) {
				// the item's words going on, on a line of their own; or a picture, of it or of one it is under
				const last = items[items.length - 1];
				items[items.length - 1] = { ...last, lines: [...last.lines, line] };
				i++;
			} else break;
		}
		const last = i - 1;
		const above = first - 1;
		const markStart = above >= 0 && !fenced.has(above) && isDoneLastLine(lines[above]) ? starts[above] : null;
		out.push({ start: starts[first], end: starts[last] + lines[last].length, firstLine: first, items, markStart });
	}
	return out;
}

/**
 * A step of an item up or down a list: the new [order] (for each place, the index the item there had) and the items
 * it went past ([passed], indices of before, from and to both included), the item beside it with the ones under it.
 */
export interface ListMove {
	order: number[];
	passed: { first: number; last: number };
}

/**
 * The item at [index] of a list whose items are this deep ([depths]), and the items under it, moved one step [down]
 * or up: past the item beside it under the same item, with the ones under that one. Null when there is none that way.
 */
export function listMove(depths: readonly number[], index: number, down: boolean): ListMove | null {
	if (index < 0 || index >= depths.length) return null;
	const blockEnd = (i: number) => {
		let e = i + 1;
		while (e < depths.length && depths[e] > depths[i]) e++;
		return e;
	};
	const depth = depths[index];
	const end = blockEnd(index);
	let passed: { first: number; last: number };
	if (down) {
		// the next one beside it starts where this one's items end
		if (end >= depths.length || depths[end] !== depth) return null;
		passed = { first: end, last: blockEnd(end) - 1 };
	} else {
		let p = index - 1;
		while (p >= 0 && depths[p] > depth) p--;
		if (p < 0 || depths[p] !== depth) return null;
		passed = { first: p, last: index - 1 };
	}
	const range = (a: number, b: number) => Array.from({ length: Math.max(0, b - a) }, (_, k) => a + k);
	const moving = range(index, end);
	const went = range(passed.first, passed.last + 1);
	const swapped = down ? [...went, ...moving] : [...moving, ...went];
	const from = Math.min(index, passed.first);
	const to = Math.max(end, passed.last + 1);
	return { order: [...range(0, from), ...swapped, ...range(to, depths.length)], passed };
}

/**
 * [items] with the one at [index] (and the items under it) moved one step [down] or up ([listMove]); null when it
 * can't go that way. The numbers stay where they were ([reordered]).
 */
export function movedItem(items: readonly NoteListItem[], index: number, down: boolean): NoteListItem[] | null {
	const m = listMove(
		items.map((it) => it.depth),
		index,
		down
	);
	return m ? reordered(items, m.order) : null;
}

/** For each of [items], the index of the item it is under (-1: the list itself). */
function parentsOf(items: readonly NoteListItem[]): number[] {
	const parents: number[] = [];
	const path: number[] = [];
	items.forEach((it, k) => {
		while (path.length > 0 && items[path[path.length - 1]].depth >= it.depth) path.pop();
		parents.push(path.length > 0 ? path[path.length - 1] : -1);
		path.push(k);
	});
	return parents;
}

/**
 * [items] put in a new [order] (for each place, the index the item there had), the numbers staying where they were:
 * under each item, and in the list itself, the numbered items take the numbers that were written there, in the same
 * order. "1. 2. 3." stays in sequence, "1. 1. 1." stays as it is written; only the words move.
 */
export function reordered(items: readonly NoteListItem[], order: readonly number[]): NoteListItem[] {
	const before = parentsOf(items);
	// the numbers written under each item (by its index), in their order
	const numbers = new Map<number, number[]>();
	items.forEach((it, k) => {
		const n = numberOf(it);
		if (n == null) return;
		const kept = numbers.get(before[k]) ?? [];
		kept.push(n);
		numbers.set(before[k], kept);
	});
	const after = order.map((i) => items[i]);
	const parents = parentsOf(after);
	return after.map((it, k) => {
		if (numberOf(it) == null) return it;
		const key = parents[k] < 0 ? -1 : order[parents[k]];
		const n = numbers.get(key)?.shift();
		return n == null ? it : numbered(it, n);
	});
}

/** [items] with every box left unticked. */
export function allUnticked(items: readonly NoteListItem[]): NoteListItem[] {
	return items.map((it) => ticked(it, false));
}

/** [text] with [list] written as [items] are now, keeping its ticked at the bottom or not ([doneLast]); the rest as it was. */
export function withList(text: string, list: NoteList, items: readonly NoteListItem[], doneLast: boolean = isDoneLast(list)): string {
	return text.slice(0, list.markStart ?? list.start) + (doneLast ? DONE_LAST + '\n' : '') + linesOf({ items }).join('\n') + text.slice(list.end);
}

/**
 * The line above a list that keeps its ticked items at the bottom, as a shopping list does: a Markdown comment, so the
 * preview, other apps and older versions of Pallino show nothing (they leave the list as it is).
 */
export const DONE_LAST = '<!-- pallino: done-last -->';

const doneLastRe = /^\s*<!--\s*pallino:\s*done-last\s*-->\s*$/i;

/** Whether [line] is [DONE_LAST], however its spaces and capitals are written. */
export function isDoneLastLine(line: string): boolean {
	return doneLastRe.test(line);
}

/** Whether [line] is an item of a list; one with a letter only when it is its list's first, "a.". */
export function isItemLine(line: string): boolean {
	return isItem(line) || /^[ \t]*a[.)](?:[ \t]|$)/.test(line);
}

/** The order of [doneLast]: for each place, the index the item there had. */
export function doneLastOrder(items: readonly NoteListItem[]): number[] {
	const parents = parentsOf(items);
	const children = new Map<number, number[]>();
	items.forEach((_, k) => {
		const c = children.get(parents[k]) ?? [];
		c.push(k);
		children.set(parents[k], c);
	});
	const order: number[] = [];
	const visit = (parent: number) => {
		// a stable sort: those not ticked first, each in the order it had
		const kids = [...(children.get(parent) ?? [])].sort((a, b) => Number(isDone(items[a])) - Number(isDone(items[b])));
		for (const k of kids) {
			order.push(k);
			visit(k);
		}
	};
	visit(-1);
	return order;
}

/**
 * [items] with the ticked ones at the bottom, each in the order it had: under each item, and in the list itself, those
 * not ticked (or without a box) first. An item goes down with the items under it; numbers stay where they were.
 */
export function doneLast(items: readonly NoteListItem[]): NoteListItem[] {
	return reordered(items, doneLastOrder(items));
}

/**
 * [text] with the box of the to-do on [line] ticked or unticked; in a list that keeps its ticked items at the bottom
 * ([DONE_LAST]), they go there. A line without a box leaves the text as it was.
 */
export function tickedTodo(text: string, line: number): string {
	const ticked = toggleTodoLine(text, line);
	if (ticked === text) return text;
	const list = noteLists(ticked).find((l) => isDoneLast(l) && line >= l.firstLine && line < l.firstLine + linesOf(l).length);
	return list ? withList(ticked, list, doneLast(list.items)) : ticked;
}

/** Whether [list] has items to move or to-dos to manage. */
export function hasListTools(list: NoteList): boolean {
	return list.items.length >= 2 || todosOf(list) > 0;
}
