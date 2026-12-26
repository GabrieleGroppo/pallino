import { taskCore } from '$lib/logic/core/sharedCore';
import type { NumberChange, NumberedItem } from '$lib/logic/core/TaskCore';

/*
 * The numbered lists of a note counting on (Obsidian's and Bear's numbered lists): which lines are of a list, and their
 * numbers, are the shared core's (NumberedList.kt). When the editor asks for them is in ui/notes/codemirror.ts.
 */

export type { NumberChange, NumberedItem };

export const numberedItem = (text: string): NumberedItem | null => taskCore().notes.numberedItem(text);

/**
 * The items of the numbered list line [at] (from 0) is an item of, in order: the adjacent ones at its level, the
 * lines of each (more indented) between them. Null when the line is not a numbered item.
 */
export const numberedList = (line: (i: number) => string, count: number, at: number): number[] | null => taskCore().notes.numberedList(line, count, at);

/** The numbers of [items] (from [numberedList]) that aren't [start], [start] + 1, … */
export const renumbered = (line: (i: number) => string, items: number[], start: number): NumberChange[] => taskCore().notes.renumbered(line, items, start);
