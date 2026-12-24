/**
 * A task just done throws confetti, or Pallino's rockets for an urgent or high one (confetti.ts). The show is loaded the
 * first time a task is done, not with the page: it isn't needed to open it (docs/WEB.md §2, the initial JavaScript).
 */

/** Urgent (1) and high (2) priority tasks get the rockets (Celebrations.ROCKETS_UP_TO). */
export const ROCKETS_UP_TO = 2;

/** A task just done (not one unticked, nor an Undo), of this priority. */
export function celebrateDone(prio: number): void {
	if (typeof window === 'undefined') return;
	// one module, imported once: the shows start in the order the tasks were done
	void import('./confetti').then((c) => c.celebrate(prio <= ROCKETS_UP_TO));
}
