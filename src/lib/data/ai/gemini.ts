import { exchange, type CloudAiApi, type CloudReply } from './CloudAiApi';

/*
 * The Gemini API of Google AI Studio (v1beta), with the user's key (data/ai/remote/GeminiApi.kt): the same model and the
 * same request as the phone's cloud step.
 */

export const GEMINI_BASE = 'https://generativelanguage.googleapis.com/v1beta';

/** Gemini 3.5 Flash-Lite: the phone's choice for its cloud steps (2026-11-02), fast, with a free tier and JSON output. */
export const GEMINI_MODEL = 'gemini-3.5-flash-lite';

async function call(key: string, path: string, body?: unknown, signal?: AbortSignal): Promise<CloudReply> {
	const answer = await exchange(`${GEMINI_BASE}/${path}`, ['x-goog-api-key', key], body == null ? undefined : JSON.stringify(body), signal);
	if (!answer) return { kind: 'offline' };
	const { status, body: text } = answer;
	if (status >= 200 && status < 300) {
		try {
			return { kind: 'ok', text: answerText(JSON.parse(text)) };
		} catch {
			return { kind: 'failed', status };
		}
	}
	// a key that is wrong, expired or deleted: 400 INVALID_ARGUMENT with this reason
	if (status === 401 || status === 403 || (status === 400 && text.includes('API_KEY_INVALID'))) return { kind: 'keyRejected' };
	if (status === 402) return { kind: 'noCredit' };
	if (status === 429) return { kind: 'rateLimited' };
	return { kind: 'failed', status };
}

export const gemini: CloudAiApi = {
	checkKey: (key, signal) => call(key, `models/${GEMINI_MODEL}`, undefined, signal),
	/** JSON mode without a schema, as on the phone: the prompt and the strict parse hold the format. */
	askJson(key, system, input, maxTokens, signal) {
		const content = (text: string) => ({ parts: [{ text }] });
		return call(
			key,
			`models/${GEMINI_MODEL}:generateContent`,
			{
				systemInstruction: content(system),
				contents: [{ ...content(input), role: 'user' }],
				// thinking counts in the tokens too
				generationConfig: { responseMimeType: 'application/json', maxOutputTokens: maxTokens, thinkingConfig: { thinkingLevel: 'LOW' } }
			},
			signal
		);
	}
};

/** The text of the first candidate, if it ended normally; thoughts are left out. */
function answerText(body: unknown): string | null {
	const candidate = (body as { candidates?: { finishReason?: string; content?: { parts?: { text?: string; thought?: boolean }[] } }[] })?.candidates?.[0];
	if (!candidate) return null;
	if ((candidate.finishReason ?? 'STOP') !== 'STOP') return null;
	const text = (candidate.content?.parts ?? [])
		.filter((p) => !p.thought)
		.map((p) => p.text ?? '')
		.join('');
	return text.trim() === '' ? null : text;
}
