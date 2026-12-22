import { first } from '$lib/data/Flow';
import type { SettingsRepository } from '$lib/data/settings/SettingsRepository';
import { MAX_NOTE_BYTES, NOTE_SYSTEM, noteTokens, tidiedNote } from '$lib/logic/notes/tidyMarkdown';
import type { AiKeyStore } from './AiKey';
import { cloudAiApis } from './cloudAiApis';
import type { TidyProblem } from './tidyProblems';

export type TidyNoteResult = { kind: 'done'; text: string } | { kind: 'problem'; message: string; profile: boolean };

/** Why a note couldn't be tidied, as its page says it. */
function message(reason: TidyProblem): string {
	switch (reason) {
		case 'keyMissing':
			return 'Tidy runs in the cloud: add your key in Profile → AI.';
		case 'keyRejected':
			return "The AI service didn't accept your key. Change it in Profile → AI.";
		case 'noCredit':
			return "Your AI account has no plan or credit. Add one on the service's site.";
		case 'rateLimited':
			return 'Your AI key is over its quota for now. Try again later.';
		case 'offline':
			return "Couldn't reach the AI service. Check the connection and try again.";
		case 'inputTooLong':
			return `Too long to tidy: AI takes notes of up to ${MAX_NOTE_BYTES / 1000} KB.`;
		case 'invalidResponse':
			return 'The AI changed more than the layout, or didn’t finish. The note stays as it was.';
		case 'failed':
			return "Couldn't tidy the note. It stays as it was.";
	}
}

/**
 * A note's Markdown put in order by AI, asked from its menu: the note's text goes to the service picked in Profile, with
 * the user's key, and comes back with the same words (tidyMarkdown.ts). Nothing is saved here.
 */
export async function tidyNote(keys: AiKeyStore, settings: SettingsRepository, text: string, signal?: AbortSignal): Promise<TidyNoteResult> {
	const problem = (reason: TidyProblem): TidyNoteResult => ({ kind: 'problem', message: message(reason), profile: reason === 'keyMissing' || reason === 'keyRejected' });
	if (text.trim() === '') return { kind: 'done', text };
	const { cloudAi } = await first(settings.observeSettings());
	const key = keys.load(cloudAi);
	if (key == null) return problem('keyMissing');
	const bytes = new TextEncoder().encode(text).length;
	if (bytes > MAX_NOTE_BYTES) return problem('inputTooLong');
	const api = cloudAiApis[cloudAi];
	const reply = await (api.askNote ?? api.askJson)(key, NOTE_SYSTEM, text, noteTokens(bytes), signal);
	if (reply.kind !== 'ok') return problem(reply.kind);
	const tidied = reply.text == null ? null : tidiedNote(reply.text, text);
	return tidied == null ? problem('invalidResponse') : { kind: 'done', text: tidied };
}
