import { StateFlow, type Flow } from '$lib/data/Flow';

/*
 * The user's Google AI Studio key, for the AI steps that run in the cloud (data/ai/local/AiKeyVault.kt): Tidy, here.
 * Kept in this browser's localStorage, for this origin only, as the session's tokens are (SessionVault.ts): never in the
 * database, so never in a backup, a download of the data or Pallino Cloud. Each computer and phone has its own.
 */

const KEY = 'pallino.aiKey';

export interface AiKeyStore {
	observeKey(): Flow<string | null>;
	load(): string | null;
	save(key: string): void;
	clear(): void;
}

export class BrowserAiKeyStore implements AiKeyStore {
	private readonly key = new StateFlow<string | null>(read());

	constructor() {
		// another tab saved or removed it
		if (typeof window !== 'undefined')
			window.addEventListener('storage', (e) => {
				if (e.key === KEY || e.key === null) this.key.value = read();
			});
	}

	observeKey(): Flow<string | null> {
		return this.key;
	}

	load(): string | null {
		return this.key.value;
	}

	save(key: string): void {
		const k = key.trim();
		if (k === '') return this.clear();
		try {
			localStorage.setItem(KEY, k);
		} catch {
			// private window, storage off: it lasts as long as the page
		}
		this.key.value = k;
	}

	clear(): void {
		try {
			localStorage.removeItem(KEY);
		} catch {
			// nothing kept
		}
		this.key.value = null;
	}
}

function read(): string | null {
	try {
		return localStorage.getItem(KEY)?.trim() || null;
	} catch {
		return null;
	}
}
