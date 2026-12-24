import { ME, type Task } from '$lib/data/tasks/Task';

/* A port of logic/People.kt (isYours). */

/**
 * Whether this computer speaks up for the task: it is yours, or nobody's (and then everyone's). Someone else's is
 * theirs to be reminded of, on their own phone or computer.
 */
export function isYours(t: Pick<Task, 'who'>): boolean {
	return t.who === '' || t.who === ME;
}
