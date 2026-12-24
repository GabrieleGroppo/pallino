import type { TaskCore } from './TaskCore';

/*
 * The one task core of the app, the shared Kotlin/JS module. It is a chunk of its own, fetched while the database
 * opens (the shell waits for both before it shows anything, ShellViewModel), so the first visit's JavaScript stays
 * small and nothing on screen ever computes without it. Once loaded, it is used synchronously: on every key typed on
 * Add, for the calendar's repeats, a task's streak and deadline, and the reminders.
 */

let loaded: TaskCore | null = null;
let loading: Promise<TaskCore> | null = null;

/** Fetches the core once; a failure (offline, before the app was cached) lets a later call try again. */
export function loadTaskCore(): Promise<TaskCore> {
	loading ??= import('./kotlinCore').then(
		(m) => (loaded = m.kotlinCore),
		(e: unknown) => {
			loading = null;
			throw e;
		}
	);
	return loading;
}

export const taskCoreLoaded = (): boolean => loaded != null;

/** The core, once [loadTaskCore] has fetched it. */
export function taskCore(): TaskCore {
	if (loaded == null) throw new Error('The task core was used before it was loaded (loadTaskCore)');
	return loaded;
}

/** What Add reads in [text]: the core's parser. */
export const parseTask: TaskCore['parse'] = (text, now, dayParts) => taskCore().parse(text, now, dayParts);
