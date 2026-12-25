import { taskCore } from '$lib/logic/core/sharedCore';
import type { TextPatch } from '$lib/logic/core/TaskCore';

/* Two texts that started from the same one, joined, so that nothing written is lost: the shared core's (MergeText.kt). */

/**
 * [mine] and [theirs], both written from [base], as one text with what each changed. Where both wrote in the same place
 * theirs comes first, then mine.
 */
export const mergeText = (base: string, mine: string, theirs: string): string => taskCore().notes.merge(base, mine, theirs);

/** What changes in [current] to make it [next], line by line: the text between two changes, and a cursor in it, stays. */
export const textChanges = (current: string, next: string): TextPatch[] => taskCore().notes.changes(current, next);
