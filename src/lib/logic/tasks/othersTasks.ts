import type { SpaceId } from '$lib/data/ids';
import { ME, type Task } from '$lib/data/tasks/Task';

/* A port of logic/tasks/OthersTasks.kt. */

/**
 * Which tasks assigned to someone else Timeline leaves out: it shows what there is for you to do, and a task of another
 * person is theirs. Those of nobody stay. In a space you own (yours alone, or one you share) they show with
 * [showWhereOwner]; in one another account shares with you ([memberOf]), never.
 */
export interface OthersTasks {
	memberOf: ReadonlySet<SpaceId>;
	showWhereOwner: boolean;
}

export const NO_OTHERS: OthersTasks = { memberOf: new Set(), showWhereOwner: false };

/** [t] is someone else's, and isn't shown. */
export function hidesTask(others: OthersTasks, t: Pick<Task, 'who' | 'space'>): boolean {
	return t.who !== '' && t.who !== ME && (others.memberOf.has(t.space) || !others.showWhereOwner);
}
