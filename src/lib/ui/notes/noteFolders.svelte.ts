/**
 * How Notes shows a space's notes of all its projects: as folders (its inbox, then each project) or every note
 * together. A way of looking, kept in this browser like the sidebar: neither in backups nor on Pallino Cloud. Folders
 * the first time.
 */
const KEY = 'pallino.notesFolders';

function read(): boolean {
	try {
		return localStorage.getItem(KEY) !== '0';
	} catch {
		return true;
	}
}

class NoteFoldersState {
	shown = $state(typeof localStorage === 'undefined' ? true : read());
}

export const noteFolders = new NoteFoldersState();

export function showNoteFolders(shown: boolean): void {
	noteFolders.shown = shown;
	try {
		localStorage.setItem(KEY, shown ? '1' : '0');
	} catch {
		// kept for this visit
	}
}
