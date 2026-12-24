import type { SavedSession } from './CloudAccount';

/*
 * Where the session's tokens are kept (the app's SessionVault): in this browser's localStorage, for this origin only,
 * never in the database (whose copy can be downloaded) nor in a backup. Every tab sees the same session: a change in
 * one is heard in the others.
 */

export interface SessionVault {
	load(): SavedSession | null;
	save(session: SavedSession): void;
	clear(): void;
	/** Called when another tab changed the session. */
	onChange(listener: () => void): () => void;
}

const KEY = 'pallino.cloud.session';

function valid(v: unknown): v is SavedSession {
	const s = v as SavedSession;
	return !!s && typeof s.server === 'string' && !!s.profile && typeof s.profile.id === 'string' && typeof s.profile.email === 'string';
}

export class LocalStorageVault implements SessionVault {
	load(): SavedSession | null {
		try {
			const v = JSON.parse(localStorage.getItem(KEY) ?? 'null');
			return valid(v) ? v : null;
		} catch {
			return null;
		}
	}

	save(session: SavedSession) {
		try {
			localStorage.setItem(KEY, JSON.stringify(session));
		} catch {
			// a private window may refuse: the session then lasts as long as this page
		}
	}

	clear() {
		try {
			localStorage.removeItem(KEY);
		} catch {
			// nothing kept, nothing to clear
		}
	}

	onChange(listener: () => void): () => void {
		if (typeof window === 'undefined') return () => {};
		const handler = (e: StorageEvent) => {
			if (e.key === KEY || e.key === null) listener();
		};
		window.addEventListener('storage', handler);
		return () => window.removeEventListener('storage', handler);
	}
}

/** In memory: for the tests, and where nothing can be kept. */
export class MemoryVault implements SessionVault {
	private session: SavedSession | null = null;

	load() {
		return this.session ? structuredClone(this.session) : null;
	}

	save(session: SavedSession) {
		this.session = structuredClone(session);
	}

	clear() {
		this.session = null;
	}

	onChange(): () => void {
		return () => {};
	}
}
