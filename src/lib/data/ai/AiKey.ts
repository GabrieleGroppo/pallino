import { StateFlow, type Flow } from '$lib/data/Flow';
import { CLOUD_AIS, type CloudAi } from './CloudAi';

/*
 * The user's own keys, one for each service AI in the cloud runs on (data/ai/local/AiKeyVault.kt): for Tidy, here.
 * Kept in this browser's localStorage, for this origin only, as the session's tokens are (SessionVault.ts): never in the
 * database, so never in a backup, a download of the data or Pallino Cloud. Each computer and phone has its own.
 */

/** Where each is kept: Google's is the one of the versions that had no other. */
const NAMES: Record<CloudAi, string> = { Google: 'pallino.aiKey', Mistral: 'pallino.aiKey.mistral' };

/** The services with a key saved. */
export type AiKeys = Partial<Record<CloudAi, string>>;

export interface AiKeyStore {
	observeKeys(): Flow<AiKeys>;
	load(service: CloudAi): string | null;
	save(service: CloudAi, key: string): void;
	clear(service: CloudAi): void;
}

export class BrowserAiKeyStore implements AiKeyStore {
	private readonly keys = new StateFlow<AiKeys>(read());

	constructor() {
		// another tab saved or removed one
		if (typeof window !== 'undefined')
			window.addEventListener('storage', (e) => {
				if (e.key === null || Object.values(NAMES).includes(e.key)) this.keys.value = read();
			});
	}

	observeKeys(): Flow<AiKeys> {
		return this.keys;
	}

	load(service: CloudAi): string | null {
		return this.keys.value[service] ?? null;
	}

	save(service: CloudAi, key: string): void {
		const k = key.trim();
		if (k === '') return this.clear(service);
		try {
			localStorage.setItem(NAMES[service], k);
		} catch {
			// private window, storage off: it lasts as long as the page
		}
		this.keys.value = { ...this.keys.value, [service]: k };
	}

	clear(service: CloudAi): void {
		try {
			localStorage.removeItem(NAMES[service]);
		} catch {
			// nothing kept
		}
		const { [service]: _, ...others } = this.keys.value;
		this.keys.value = others;
	}
}

function read(): AiKeys {
	const keys: AiKeys = {};
	try {
		for (const service of CLOUD_AIS) {
			const key = localStorage.getItem(NAMES[service])?.trim();
			if (key) keys[service] = key;
		}
	} catch {
		// storage off: none
	}
	return keys;
}
