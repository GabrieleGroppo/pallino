/*
 * Where a note was left on this computer: the cursor, and the line at the top of the screen. The note opens there the
 * next time, to read or to write. Kept in this browser only (localStorage), a convenience: without it a note opens at
 * its start, as a note never opened does. Lines are the text's own, from 0; the cursor's line is known again by its
 * words when lines came or went above it (the note written on the phone meanwhile).
 */

export const PLACES_KEY = 'pallino.notePlaces';
/** The notes whose place is kept: the ones left last. */
const KEPT = 300;

export interface NotePlace {
	/** The cursor's line, and how far into it. */
	line: number;
	column: number;
	/** The line at the top of the screen. */
	top: number;
	/** The words of the cursor's line, in short ([mark]); empty for a line without any. */
	mark: string;
}

/** A line's words in a few characters: enough to know the line again, not to read it. */
export function mark(line: string): string {
	const words = line.trim();
	if (words === '') return '';
	let h = 5381;
	for (let i = 0; i < words.length; i++) h = (Math.imul(h, 33) ^ words.charCodeAt(i)) >>> 0;
	return h.toString(36);
}

/** [place] in a text of [lines] that may have changed: the cursor by its line's words, and the top moved as much. */
export function placeIn(place: NotePlace, lines: string[]): NotePlace {
	const last = Math.max(0, lines.length - 1);
	let at = Math.min(place.line, last);
	if (place.mark !== '' && mark(lines[at] ?? '') !== place.mark) {
		// the nearest line with those words, if any is left
		for (let d = 1; d <= last; d++) {
			if (at - d >= 0 && mark(lines[at - d]) === place.mark) {
				at -= d;
				break;
			}
			if (at + d <= last && mark(lines[at + d]) === place.mark) {
				at += d;
				break;
			}
		}
	}
	const top = Math.min(last, Math.max(0, place.top + (at - Math.min(place.line, last))));
	return { ...place, line: at, column: Math.min(place.column, (lines[at] ?? '').length), top };
}

type Stored = Record<string, [line: number, column: number, top: number, mark: string, at: number]>;

function read(): Stored {
	try {
		const v = JSON.parse(localStorage.getItem(PLACES_KEY) ?? '{}') as unknown;
		return v && typeof v === 'object' && !Array.isArray(v) ? (v as Stored) : {};
	} catch {
		return {};
	}
}

export function readPlace(id: string): NotePlace | null {
	const p = read()[id];
	if (!Array.isArray(p) || !p.slice(0, 3).every((n) => Number.isInteger(n) && (n as number) >= 0)) return null;
	return { line: p[0], column: p[1], top: p[2], mark: typeof p[3] === 'string' ? p[3] : '' };
}

export function keepPlace(id: string, place: NotePlace) {
	try {
		const all = read();
		all[id] = [place.line, place.column, place.top, place.mark, Date.now()];
		const ids = Object.keys(all);
		if (ids.length > KEPT) for (const old of ids.sort((a, b) => all[a][4] - all[b][4]).slice(0, ids.length - KEPT)) delete all[old];
		localStorage.setItem(PLACES_KEY, JSON.stringify(all));
	} catch {
		// no storage: the note opens at its start
	}
}

/** Erase everything, and a note deleted: no place is left behind. */
export function forgetPlaces(id?: string) {
	try {
		if (id == null) localStorage.removeItem(PLACES_KEY);
		else {
			const all = read();
			delete all[id];
			localStorage.setItem(PLACES_KEY, JSON.stringify(all));
		}
	} catch {
		// nothing was kept
	}
}
