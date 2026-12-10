import type { Tidied } from '$lib/logic/tasks/Tidied';

/*
 * What Tidy can come to, and what Add and the toasts say of it: apart from TidyTask.ts, which is loaded only when a task
 * is tidied (its prompt and protocol aren't part of the first JavaScript of the page).
 */

/** What the AI takes of a task at most (TaskTidyProtocol.MAX_INPUT_BYTES). */
const MAX_INPUT_BYTES = 2000;

/** Why there is no AI reading. */
export type TidyProblem = 'keyMissing' | 'keyRejected' | 'rateLimited' | 'offline' | 'inputTooLong' | 'invalidResponse' | 'failed';

export type TidyResult = { kind: 'done'; tidied: Tidied } | { kind: 'problem'; reason: TidyProblem };

/** Why a task couldn't be tidied, as Add and the toast say it (tidyProblem in CaptureViewModel.kt). */
export function tidyProblemMessage(reason: TidyProblem): string {
	switch (reason) {
		case 'keyMissing':
			return 'Tidy runs in the cloud: add your Google AI Studio key in Profile → Tidy.';
		case 'keyRejected':
			return "Google AI Studio didn't accept your key. Change it in Profile → Tidy.";
		case 'rateLimited':
			return 'Your Google AI Studio key is over its quota for now. Try again later.';
		case 'offline':
			return "Couldn't reach Google AI Studio. Check the connection and try again.";
		case 'inputTooLong':
			return `Too long to tidy: AI takes up to ${MAX_INPUT_BYTES} UTF-8 bytes.`;
		case 'invalidResponse':
			return "The AI's answer didn't fit the task. It stays as written; try again.";
		case 'failed':
			return "Couldn't tidy the task. It stays as written.";
	}
}

/** What, failing as a task is saved, is worth a toast: what the user can set right in Profile. */
export const TOLD_ON_SAVE: TidyProblem[] = ['keyMissing', 'keyRejected', 'rateLimited'];

