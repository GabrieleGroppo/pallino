import { personKey } from '$lib/data/spaces/Space';

/*
 * What is typed on Add to steer Add itself, not the task or the note: a word that turns it into another kind
 * ("tt ", "nn ", "ll ", "bb "), and "/" or "\" followed by a space's name, which moves it to that space. Both are taken
 * out of the text once they have done their job, so the task or the note never says them.
 */

/** What Add writes. */
export type AddMode = 'task' | 'note' | 'list' | 'bookmark';

/** The word that turns Add into each kind, typed on its own and followed by a space. */
export const MODE_WORDS: Record<AddMode, string> = { task: 'tt', note: 'nn', list: 'll', bookmark: 'bb' };

const MODE_OF: Record<string, AddMode> = Object.fromEntries(Object.entries(MODE_WORDS).map(([m, w]) => [w, m as AddMode]));

/** The text once a command is out of it, and where the cursor goes. */
export interface Cut {
	text: string;
	cursor: number;
}

/** A mode word just finished with a space: the kind it asks for, and the text without it. */
export interface ModeWord extends Cut {
	mode: AddMode;
	/** The word as it was typed ("nn", or "Nn" from a phone's capital): to put it back. */
	word: string;
}

/**
 * "Buy milk nn " → a note, "Buy milk". The word is on its own (at the start, or after a space) and the space after it
 * has just been typed: right before [cursor]. Any case, for the capital a phone's keyboard puts at the start.
 */
export function modeWordAt(text: string, cursor: number): ModeWord | null {
	const before = text.slice(0, clamp(cursor, text));
	const m = /(?:^|\s)([a-z]{2}) $/iu.exec(before);
	if (!m) return null;
	const mode = MODE_OF[m[1].toLowerCase()];
	if (!mode) return null;
	const start = before.length - m[1].length - 1;
	return { mode, word: m[1], ...cut(text, start, before.length) };
}

/** A "/" or "\" being typed at the start of a word, right before [cursor]: what follows it so far. */
export interface SpaceToken {
	/** The name typed so far, without the slash. */
	typed: string;
	/** Where the slash is. */
	start: number;
}

const SPACE_TOKEN = /(?<!\S)[/\\]([\p{L}\p{N}_-]*)$/u;
const SPACE_DONE = /(?<!\S)[/\\]([\p{L}\p{N}_-]+) $/u;

/** "/uni" at the cursor; not "3/11" or "and/or", where the slash is inside a word. */
export function spaceTokenAt(text: string, cursor: number): SpaceToken | null {
	const before = text.slice(0, clamp(cursor, text));
	const m = SPACE_TOKEN.exec(before);
	return m ? { typed: m[1], start: before.length - m[0].length } : null;
}

/**
 * The spaces [typed] can be: those whose name starts with it, then those with a word that does ("proj" → "Side
 * project"). Case, spaces and marks don't count: "/side-p" is "Side project". Nothing typed yet: all of them.
 */
export function spacesMatching<T extends { name: string }>(spaces: T[], typed: string): T[] {
	const key = personKey(typed);
	if (key === '') return spaces.slice();
	const whole = spaces.filter((s) => personKey(s.name).startsWith(key));
	const word = spaces.filter((s) => !whole.includes(s) && s.name.split(/[\s_-]+/u).some((w) => personKey(w).startsWith(key)));
	return [...whole, ...word];
}

/** The space a slash command finished with a space ("/uni ") names, and the text without the command. */
export interface SpaceChosen<T> extends Cut {
	space: T;
}

/**
 * "Call the notary /uni " → University, when one space is named so or only one can be: the command goes, the rest
 * stays. Two that could be ("/s" for Sport and Studio) choose nothing: the list under the field is there for them.
 */
export function spaceCommandDone<T extends { name: string }>(text: string, cursor: number, spaces: T[]): SpaceChosen<T> | null {
	const before = text.slice(0, clamp(cursor, text));
	const m = SPACE_DONE.exec(before);
	if (!m) return null;
	const matches = spacesMatching(spaces, m[1]);
	const space = matches.find((s) => personKey(s.name) === personKey(m[1])) ?? (matches.length === 1 ? matches[0] : null);
	if (!space) return null;
	return { space, ...cut(text, before.length - m[0].length, before.length) };
}

/**
 * The shortest "/…" that moves Add to [space] when a space follows it: "/u" for University, "/sp" for Sport beside
 * Side project; the whole name, without its spaces, when nothing shorter can be only it.
 */
export function shortestCommand<T extends { name: string }>(spaces: T[], space: T): string {
	const name = space.name.trim().replace(/\s+/gu, '-');
	for (let n = 1; n < name.length; n++) {
		const typed = name.slice(0, n);
		if (/[_-]$/u.test(typed)) continue;
		if (spaceCommandDone(`/${typed} `, typed.length + 2, spaces)?.space === space) return `/${typed.toLowerCase()}`;
	}
	return `/${name.toLowerCase()}`;
}

/**
 * [text] without [start, end), and the cursor where it was: where the writing goes on. The space between two words
 * stays one ("Buy /uni milk" → "Buy milk"), and the one before the cursor stays ("Buy milk /uni" → "Buy milk ").
 */
export function cut(text: string, start: number, end: number): Cut {
	let to = end;
	const spaceBefore = start === 0 || /\s/u.test(text[start - 1]);
	if (spaceBefore && /^[ \t]/u.test(text.slice(to))) to += 1;
	return { text: text.slice(0, start) + text.slice(to), cursor: start };
}

/**
 * What a kind's first field gets when Add turns into it: what was written in the other one, after what it had. A
 * bookmark takes it as its link when it is one, else as its title.
 */
export function carried(into: string, moved: string): string {
	const a = into.trimEnd();
	const b = moved.trim();
	if (b === '') return into;
	return a === '' ? b : `${a} ${b}`;
}

function clamp(cursor: number, text: string): number {
	return Math.max(0, Math.min(cursor, text.length));
}
