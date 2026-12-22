import { taskCore } from '$lib/logic/core/sharedCore';
import { exchange, type CloudAiApi, type CloudReply } from './CloudAiApi';

/*
 * The API of Mistral AI, with the user's key: its model, its format and its errors are the shared Kotlin core's
 * (logic/ai/MistralChat.kt), the same as the phone's. Here is only the exchange, with fetch.
 */

/** Mistral 5 Nano, for the notes: quick and cheap on long texts. In public preview since 2026-12-17. */
export const NOTE_MODEL = 'mistral-5-nano';
/** Where Nano isn't there (a preview may go), or stops halfway: GLM 5.3 Flash of Z.ai, on Mistral's API with the same key. */
export const NOTE_FALLBACK = 'zai-glm-5-3-flash';
/** They may think before they answer, and what they think counts in the tokens: room for it. */
const THINKING_TOKENS = 8192;

async function call(key: string, url: string, body?: string, signal?: AbortSignal): Promise<CloudReply> {
	const { mistral } = taskCore();
	const answer = await exchange(url, mistral.authorization(key), body, signal);
	if (!answer) return { kind: 'offline' };
	const { status, text } = mistral.read(answer.status, answer.body);
	switch (status) {
		case 'Ok':
			return { kind: 'ok', text };
		case 'KeyRejected':
			return { kind: 'keyRejected' };
		case 'NoCredit':
			return { kind: 'noCredit' };
		case 'RateLimited':
			return { kind: 'rateLimited' };
		case 'Failed':
			return { kind: 'failed', status: answer.status };
	}
}

export const mistral: CloudAiApi = {
	checkKey: (key, signal) => call(key, taskCore().mistral.keyCheck, undefined, signal),
	askJson: (key, system, input, maxTokens, signal) => call(key, taskCore().mistral.questions, taskCore().mistral.question(system, input, maxTokens), signal),
	/** The core's question, to the notes' models. */
	async askNote(key, system, input, maxTokens, signal) {
		const { questions, question } = taskCore().mistral;
		// how much Nano thinks can't be told to it, as far as its page says; GLM thinks at least a little
		const { reasoning_effort: _, ...asked } = JSON.parse(question(system, input, maxTokens + THINKING_TOKENS));
		const ask = (model: string, more = {}) => call(key, questions, JSON.stringify({ ...asked, model, ...more }), signal);
		const reply = await ask(NOTE_MODEL);
		if (reply.kind !== 'failed' && !(reply.kind === 'ok' && reply.text == null)) return reply;
		return ask(NOTE_FALLBACK, { reasoning_effort: 'low' });
	}
};
