/*
 * The Gemini API of Google AI Studio (v1beta), with the user's key (data/ai/remote/GeminiApi.kt and
 * GeminiAiProvider.kt): the same model and the same request as the phone's cloud step. The key goes in a header, never
 * in the address. The browser calls Google directly: nothing passes through Pallino's server.
 */

export const GEMINI_BASE = 'https://generativelanguage.googleapis.com/v1beta';

/** Gemini 3.5 Flash-Lite: the phone's choice for its cloud steps (2026-11-02), fast, with a free tier and JSON output. */
export const GEMINI_MODEL = 'gemini-3.5-flash-lite';

/** What an exchange came to. */
export type GeminiReply =
	| { kind: 'ok'; body: unknown }
	| { kind: 'keyRejected' }
	| { kind: 'rateLimited' }
	| { kind: 'offline' }
	| { kind: 'failed'; status: number };

async function call(key: string, method: 'GET' | 'POST', path: string, body: unknown, signal?: AbortSignal): Promise<GeminiReply> {
	let response: Response;
	try {
		response = await fetch(`${GEMINI_BASE}/${path}`, {
			method,
			headers: { Accept: 'application/json', 'x-goog-api-key': key, ...(body != null ? { 'Content-Type': 'application/json' } : {}) },
			body: body != null ? JSON.stringify(body) : undefined,
			signal,
			// nothing of Pallino's goes with it
			credentials: 'omit',
			referrerPolicy: 'no-referrer'
		});
	} catch (e) {
		if ((e as Error).name === 'AbortError') throw e;
		return { kind: 'offline' };
	}
	const text = await response.text().catch(() => '');
	if (response.ok) {
		try {
			return { kind: 'ok', body: JSON.parse(text) };
		} catch {
			return { kind: 'failed', status: response.status };
		}
	}
	if (response.status === 401 || response.status === 403) return { kind: 'keyRejected' };
	// a key that is wrong, expired or deleted: 400 INVALID_ARGUMENT with this reason
	if (response.status === 400) return text.includes('API_KEY_INVALID') ? { kind: 'keyRejected' } : { kind: 'failed', status: 400 };
	if (response.status === 429) return { kind: 'rateLimited' };
	return { kind: 'failed', status: response.status };
}

/** The model's description: answers only to a key that may use it. Carries nothing of the user's. */
export function checkKey(key: string, signal?: AbortSignal): Promise<GeminiReply> {
	return call(key, 'GET', `models/${GEMINI_MODEL}`, null, signal);
}

/**
 * A request for JSON in [system]'s format about [input], in at most [maxTokens] (thinking counts too). JSON mode
 * without a schema, as on the phone: the prompt and the strict parse hold the format.
 */
export function generateJson(key: string, system: string, input: string, maxTokens: number, thinking: 'LOW' | 'MEDIUM', signal?: AbortSignal): Promise<GeminiReply> {
	const content = (text: string) => ({ parts: [{ text }] });
	return call(
		key,
		'POST',
		`models/${GEMINI_MODEL}:generateContent`,
		{
			systemInstruction: content(system),
			contents: [{ ...content(input), role: 'user' }],
			generationConfig: { responseMimeType: 'application/json', maxOutputTokens: maxTokens, thinkingConfig: { thinkingLevel: thinking } }
		},
		signal
	);
}

/** The text of the first candidate, if it ended normally; thoughts are left out. */
export function answerText(body: unknown): string | null {
	const candidate = (body as { candidates?: { finishReason?: string; content?: { parts?: { text?: string; thought?: boolean }[] } }[] })?.candidates?.[0];
	if (!candidate) return null;
	if ((candidate.finishReason ?? 'STOP') !== 'STOP') return null;
	const text = (candidate.content?.parts ?? [])
		.filter((p) => !p.thought)
		.map((p) => p.text ?? '')
		.join('');
	return text.trim() === '' ? null : text;
}
