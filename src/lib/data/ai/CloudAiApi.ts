/*
 * The API of one service of AI in the cloud, with the user's key (data/ai/remote/CloudAiApi.kt): its addresses, its
 * format and its errors. The browser calls the service directly: nothing passes through Pallino's server.
 */

/** What an exchange came to. */
export type CloudReply =
	/** What the model wrote; null when it didn't finish by itself (cut short, blocked) or gave no answer. */
	| { kind: 'ok'; text: string | null }
	| { kind: 'keyRejected' }
	/** The key is good, its account isn't paid for (402). */
	| { kind: 'noCredit' }
	| { kind: 'rateLimited' }
	| { kind: 'offline' }
	| { kind: 'failed'; status: number };

export interface CloudAiApi {
	/** The model's description: answers only to a key that may use it. Carries nothing of the user's. */
	checkKey(key: string, signal?: AbortSignal): Promise<CloudReply>;
	/** Asks for JSON in [system]'s format about [input], in at most [maxTokens]: one task, so with little thinking. */
	askJson(key: string, system: string, input: string, maxTokens: number, signal?: AbortSignal): Promise<CloudReply>;
	/** As [askJson], about a whole note, where the service has a model of its own for it. */
	askNote?(key: string, system: string, input: string, maxTokens: number, signal?: AbortSignal): Promise<CloudReply>;
}

/**
 * Sends [body] (none: a GET) to [url] with the key in the header [auth], never in the address. Null when the service
 * can't be reached; stopped by [signal], it throws.
 */
export async function exchange(url: string, auth: readonly [string, string], body?: string, signal?: AbortSignal): Promise<{ status: number; body: string } | null> {
	try {
		const response = await fetch(url, {
			method: body == null ? 'GET' : 'POST',
			headers: [['Accept', 'application/json'], [...auth], ...(body == null ? [] : [['Content-Type', 'application/json'] as [string, string]])],
			body,
			signal,
			// nothing of Pallino's goes with it
			credentials: 'omit',
			referrerPolicy: 'no-referrer'
		});
		return { status: response.status, body: await response.text() };
	} catch (e) {
		if ((e as Error).name === 'AbortError') throw e;
		return null;
	}
}
