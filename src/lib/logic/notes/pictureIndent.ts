import { imageLineRe, MAX_PICTURE_LEVEL } from './noteImages';
import { isLettered, letterLineRe, letterOf, letterValue } from './letteredLists';
import type { TextEdit } from './format';

/*
 * A picture under an item of a list: indented as far as the item's words, as Markdown writes what is of an item
 * (Obsidian and GitHub draw it there too). Under another line, one step in. Pure.
 */

const itemRe = /^([ \t]*)((?:[-*+]|\d{1,9}[.)])[ \t]+)(\[[ xX]\](?:[ \t]+|$))?(.*)$/u;
/** The same for an item with a letter, where it is known to be one (letteredLists.ts). */
const letterItemRe = /^([ \t]*)([a-c]?[a-z][.)][ \t]+)(\[[ xX]\](?:[ \t]+|$))?(.*)$/u;

/** How far in [text] starts: a tab takes four spaces. */
export function indentWidth(text: string): number {
	let w = 0;
	for (const c of text) {
		if (c === ' ') w++;
		else if (c === '\t') w += 4;
		else break;
	}
	return w;
}

/** An item of a list a line can be under: its [line], how far in it is, and the indent of what is under it. */
export interface OpenItem {
	line: number;
	width: number;
	under: string;
}

/** The items line [at] (from 0) can be under, the outermost first; none when what is above it is no list. */
export function itemsOver(line: (i: number) => string, at: number): OpenItem[] {
	const out: OpenItem[] = [];
	for (let i = at - 1; i >= 0 && at - i <= 300; i--) {
		const text = line(i);
		if (text.trim() === '') continue;
		const width = indentWidth(text);
		const m = itemRe.exec(text) ?? (isLettered(line, i) ? letterItemRe.exec(text) : null);
		if (m) {
			if (out.length === 0 || width < out[0].width) out.unshift({ line: i, width, under: underOf(m) });
			if (width === 0) break;
		} else if (width === 0) break;
	}
	return out;
}

/** The indent of what is under an item: as far as its words. */
const underOf = (item: RegExpExecArray) => item[1] + ' '.repeat(item[2].trimEnd().length + 1);

/** How deep a picture that starts [width] in is: a step for each item it is under, or one where there is no list. */
export function pictureLevel(widths: readonly number[], width: number): number {
	return widths.length === 0 ? Number(width >= 2) : Math.min(widths.filter((w) => w < width).length, MAX_PICTURE_LEVEL);
}

/** The indent of picture line [at] one step further in ([more]) or back; null when it can't go that way. */
export function pictureStep(line: (i: number) => string, at: number, more: boolean): string | null {
	const items = itemsOver(line, at);
	const steps = ['', ...(items.length === 0 ? ['  '] : items.map((i) => i.under))];
	const level = pictureLevel(items.map((i) => i.width), indentWidth(line(at)));
	return steps[level + (more ? 1 : -1)] ?? null;
}

/** The start of the item after item [text]: its mark again, a number one more, a box not ticked. */
export function nextItem(text: string): string {
	const m = itemRe.exec(text) ?? letterItemRe.exec(text);
	if (!m) return '';
	const mark = m[2].trimEnd();
	const [, at, delim] = /^(\d+|[a-z]+)([.)])$/.exec(mark) ?? [];
	const next = at == null ? mark : (/^\d/.test(at) ? Number(at) + 1 : letterOf(letterValue(at) + 1)) + delim;
	return `${m[1]}${next} ${m[3] ? '[ ] ' : ''}`;
}

/**
 * Picture [body] added in a list, at [line] with [before] over it: under the item, writing going on in the next one.
 * In an item with nothing in it yet, just after another, it goes under that one. Null out of a list.
 */
export function pictureInList(line: string, before: string | null, body: string): TextEdit | null {
	const letter = letterLineRe.exec(line);
	// the one after the item over it, or the first
	const lettered = letter != null && (letter[2] === 'a' || (before != null && letterLineRe.exec(before)?.[2] === letterOf(letterValue(letter[2]) - 1)));
	const item = line.includes('\n') ? null : lettered ? letterItemRe.exec(line) : itemRe.exec(line);
	if (!item) return null;
	if (item[4].trim() === '') {
		const over = before == null ? null : lettered ? letterItemRe.exec(before) : itemRe.exec(before);
		const indent = over && over[4].trim() !== '' ? underOf(over) : before != null && imageLineRe.test(before) ? /^[ \t]*/.exec(before)![0] : '';
		if (indent === '') return null;
		const insert = `${indent}${body}\n${line}`;
		return { from: 0, to: line.length, insert, start: insert.length, end: insert.length };
	}
	const insert = `\n${underOf(item)}${body}\n${nextItem(line)}`;
	return { from: line.length, to: line.length, insert, start: line.length + insert.length, end: line.length + insert.length };
}
