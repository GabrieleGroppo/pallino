import type { NoteType } from '$lib/data/notes/Note';

/*
 * How a note's page shows it (data/notes/NoteModeRepository.kt): locked, it is only read (its preview, where a to-do
 * can still be ticked); else it is written, Live (rendered as it is typed) or as Markdown. Chosen for each note and kept
 * in this browser only: a way of looking at it, not the user's data, so neither in backups nor on Pallino Cloud.
 * Elsewhere the note opens in its kind's mode.
 */

export const MODES_KEY = 'pallino.noteModes';
/** The notes whose mode is kept: the ones chosen last. */
const KEPT = 300;

export type Writing = 'live' | 'markdown';

export interface NoteMode {
	locked: boolean;
	writing: Writing;
}

/** A note never given a mode (NoteViewModel.kt, modeOf): lists and bookmarks open locked, the rest to be written, Live. */
export function modeOf(type: NoteType): NoteMode {
	return { locked: type === 'list' || type === 'bookmark', writing: 'live' };
}

type Stored = Record<string, [locked: 0 | 1, writing: 'l' | 'm', at: number]>;

function read(): Stored {
	try {
		const v = JSON.parse(localStorage.getItem(MODES_KEY) ?? '{}') as unknown;
		return v && typeof v === 'object' && !Array.isArray(v) ? (v as Stored) : {};
	} catch {
		return {};
	}
}

/** The mode chosen for note [id], or its kind's. */
export function readMode(id: string, type: NoteType): NoteMode {
	const m = read()[id];
	if (!Array.isArray(m) || (m[0] !== 0 && m[0] !== 1) || (m[1] !== 'l' && m[1] !== 'm')) return modeOf(type);
	return { locked: m[0] === 1, writing: m[1] === 'm' ? 'markdown' : 'live' };
}

export function keepMode(id: string, mode: NoteMode) {
	try {
		const all = read();
		all[id] = [mode.locked ? 1 : 0, mode.writing === 'markdown' ? 'm' : 'l', Date.now()];
		const ids = Object.keys(all);
		if (ids.length > KEPT) for (const old of ids.sort((a, b) => all[a][2] - all[b][2]).slice(0, ids.length - KEPT)) delete all[old];
		localStorage.setItem(MODES_KEY, JSON.stringify(all));
	} catch {
		// no storage: the note opens in its kind's mode
	}
}

/** Erase everything, and a note deleted: no mode is left behind. */
export function forgetModes(id?: string) {
	try {
		if (id == null) localStorage.removeItem(MODES_KEY);
		else {
			const all = read();
			if (!(id in all)) return;
			delete all[id];
			localStorage.setItem(MODES_KEY, JSON.stringify(all));
		}
	} catch {
		// nothing was kept
	}
}
