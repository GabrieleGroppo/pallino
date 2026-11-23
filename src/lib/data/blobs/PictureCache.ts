/*
 * The pictures of notes this browser has (the phone keeps them in its files): in the Cache Storage, under a path of
 * their own that is never asked of the network, named by their file ("<sha256>.webp"). A picture is the same bytes
 * forever, so a picture here never needs asking again. Where the Cache Storage can't be used (a private window, an
 * address that isn't secure), they are kept for the page's life only.
 */

const CACHE = 'pallino-pictures-1';
const memory = new Map<string, Blob>();

const keyOf = (file: string) => `/__pallino/pictures/${encodeURIComponent(file)}`;

async function open(): Promise<Cache | null> {
	try {
		return typeof caches === 'undefined' ? null : await caches.open(CACHE);
	} catch {
		return null;
	}
}

/** Picture [file], if this browser has it. */
export async function cachedPicture(file: string): Promise<Blob | null> {
	const here = memory.get(file);
	if (here) return here;
	const cache = await open();
	try {
		const r = await cache?.match(keyOf(file));
		return r ? await r.blob() : null;
	} catch {
		return null;
	}
}

/**
 * Keeps picture [file] in this browser. False when the browser refused to (its storage is full): it stays in memory, for
 * this page. Where there is no Cache Storage nothing is kept longer than that, and it says so to whoever opens the app.
 */
export async function keepPicture(file: string, picture: Blob, type: string): Promise<boolean> {
	memory.set(file, picture);
	const cache = await open();
	try {
		await cache?.put(keyOf(file), new Response(picture, { headers: { 'Content-Type': type, 'Content-Length': String(picture.size) } }));
		// kept by the cache now: the page needn't hold it twice
		if (cache) memory.delete(file);
		return true;
	} catch {
		// full, or refused: it stays in memory for this page
		return false;
	}
}

/** Picture [file] goes from this browser. */
export async function forgetPicture(file: string): Promise<void> {
	memory.delete(file);
	const cache = await open();
	try {
		await cache?.delete(keyOf(file));
	} catch {
		// not there to go
	}
}

/** Every picture goes from this browser. */
export async function forgetPictures(): Promise<void> {
	memory.clear();
	try {
		if (typeof caches !== 'undefined') await caches.delete(CACHE);
	} catch {
		// not there to go
	}
}

/** The SHA-256 of [bytes], in hex: a picture's name says what its bytes are. */
export async function sha256Hex(bytes: ArrayBuffer): Promise<string> {
	const digest = await crypto.subtle.digest('SHA-256', bytes);
	return [...new Uint8Array(digest)].map((b) => b.toString(16).padStart(2, '0')).join('');
}
