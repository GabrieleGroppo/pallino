/*
 * The notes that are locked (data/notes/NoteModeRepository.kt): one that is locked is only read, its to-dos still
 * ticked. Kept in this browser alone: a way of looking at a note, not the user's data, so neither in backups nor on
 * Pallino Cloud. Elsewhere the note opens to be written.
 */

/** Its earlier versions kept here how a note was written too ("l", "m"): it isn't read any more. */
export const LOCKS_KEY = 'pallino.noteModes';
/** The notes kept: the ones locked or opened last. */
const KEPT = 300;

type Stored = Record<string, [locked: 0 | 1, writing: string, at: number]>;

function read(): Stored {
	try {
		const v = JSON.parse(localStorage.getItem(LOCKS_KEY) ?? '{}') as unknown;
		return v && typeof v === 'object' && !Array.isArray(v) ? (v as Stored) : {};
	} catch {
		return {};
	}
}

/** Whether note [id] is locked: one never locked is to be written. */
export function isLocked(id: string): boolean {
	const m = read()[id];
	return Array.isArray(m) && m[0] === 1;
}

export function keepLock(id: string, locked: boolean) {
	try {
		const all = read();
		all[id] = [locked ? 1 : 0, 'l', Date.now()];
		const ids = Object.keys(all);
		if (ids.length > KEPT) for (const old of ids.sort((a, b) => all[a][2] - all[b][2]).slice(0, ids.length - KEPT)) delete all[old];
		localStorage.setItem(LOCKS_KEY, JSON.stringify(all));
	} catch {
		// no storage: the note opens to be written
	}
}

/** Erase everything, or a note deleted: nothing is left behind. */
export function forgetLocks(id?: string) {
	try {
		if (id == null) localStorage.removeItem(LOCKS_KEY);
		else {
			const all = read();
			if (!(id in all)) return;
			delete all[id];
			localStorage.setItem(LOCKS_KEY, JSON.stringify(all));
		}
	} catch {
		// nothing was kept
	}
}
