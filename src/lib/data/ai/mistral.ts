import { taskCore } from '$lib/logic/core/sharedCore';
import { exchange, type CloudAiApi, type CloudReply } from './CloudAiApi';

/*
 * The API of Mistral AI, with the user's key: its model, its format and its errors are the shared Kotlin core's
 * (logic/ai/MistralChat.kt), the same as the phone's. Here is only the exchange, with fetch.
 */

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
	askJson: (key, system, input, maxTokens, signal) => call(key, taskCore().mistral.questions, taskCore().mistral.question(system, input, maxTokens), signal)
};
