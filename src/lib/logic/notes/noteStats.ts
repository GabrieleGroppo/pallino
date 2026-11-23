import { fencedLines, headingLineRe, todoLineRe } from './markdownBlocks';

/*
 * What a note's text uses (NoteStats in logic/NoteLanguage.kt), in a module of its own: the database's worker counts
 * the to-dos where the text is, for the checklist filters, without the rest of the note's language.
 */

/** What the note uses: to-dos, open to-dos, headings. */
export interface NoteStats {
	todos: number;
	todosOpen: number;
	hasHeading: boolean;
}

export function noteStats(body: string): NoteStats {
	const code = body.includes('```') || body.includes('~~~') || body.includes('$$') ? fencedLines(body) : new Set<number>();
	let todos = 0;
	let todosOpen = 0;
	let hasHeading = false;
	body.split('\n').forEach((l, i) => {
		if (code.has(i)) return;
		if (todoLineRe.test(l)) {
			todos++;
			if (l.includes('[ ]')) todosOpen++;
		} else if (!hasHeading && headingLineRe.test(l)) hasHeading = true;
	});
	return { todos, todosOpen, hasHeading };
}
