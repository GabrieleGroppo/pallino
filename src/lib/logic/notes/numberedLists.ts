import { letterOf, letterValue } from './letteredLists';

/*
 * The numbered lists of a note counting on: an item put in, taken out or moved, and the items next to it, at its level,
 * take their numbers again from the list's first (Obsidian's and Bear's numbered lists). Only adjacent items: a blank
 * line or a line less indented ends the list. Lists with letters (letteredLists.ts) count the same way.
 */

/** "1. ", "  12) ", "> 3. ", "b. ": the line's prefix (indent and quote marks), its number or letter and its delimiter. */
const ITEM = /^((?:[ \t]*>)*[ \t]*)(\d{1,9}|[a-c]?[a-z])([.)])(?=[ \t]|$)/u;

export interface NumberedItem {
	/** The indent and the quote marks before the number: the same for the items of one list. */
	lead: string;
	number: number;
	/** Where the number is in the line. */
	from: number;
	to: number;
	delim: string;
	/** It is a letter: an item only in a list that starts from "a". */
	letters: boolean;
}

export function numberedItem(text: string): NumberedItem | null {
	const m = ITEM.exec(text);
	if (!m) return null;
	const letters = !/^\d/.test(m[2]);
	return { lead: m[1], number: letters ? letterValue(m[2]) : Number(m[2]), from: m[1].length, to: m[1].length + m[2].length, delim: m[3], letters };
}

/** What a line under an item can be and still be of it: more indented than the item (its words, its own list). */
function inside(text: string, lead: string): boolean {
	if (text.trim() === '' || text.trim() === '>') return false;
	const own = /^((?:[ \t]*>)*[ \t]*)/u.exec(text)![1];
	return own.length > lead.length && own.startsWith(lead);
}

/**
 * The items of the numbered list line [at] (from 0) is an item of, in order: the adjacent ones at its level, the
 * lines of each (more indented) between them. Null when the line is not a numbered item.
 */
export function numberedList(line: (i: number) => string, count: number, at: number): number[] | null {
	const first = numberedItem(line(at));
	if (!first) return null;
	const same = (i: number) => {
		const it = numberedItem(line(i));
		return it != null && it.lead === first.lead && it.delim === first.delim && it.letters === first.letters;
	};
	let start = at;
	for (let i = at - 1; i >= 0; i--) {
		if (same(i)) start = i;
		else if (!inside(line(i), first.lead)) break;
	}
	const items: number[] = [];
	for (let i = start; i < count; i++) {
		if (same(i)) items.push(i);
		else if (!inside(line(i), first.lead)) break;
	}
	return items;
}

export interface NumberChange {
	line: number;
	from: number;
	to: number;
	insert: string;
}

/** The numbers of [items] (from [numberedList]) that aren't [start], [start] + 1, … */
export function renumbered(line: (i: number) => string, items: number[], start: number): NumberChange[] {
	const out: NumberChange[] = [];
	items.forEach((i, k) => {
		const it = numberedItem(line(i))!;
		const want = it.letters ? letterOf(start + k) : String(start + k);
		if (line(i).slice(it.from, it.to) !== want) out.push({ line: i, from: it.from, to: it.to, insert: want });
	});
	return out;
}
