import { longDay } from '$lib/logic/pool/labels';
import { isoDate, parseIsoDate, partsOf, type LocalDate } from '$lib/logic/time';

/*
 * Port of logic/notes/DayNote.kt and ui/notes/NoteName.kt. The note of a day, as a diary has a page for each: it is
 * called by its date ("2026-12-23"), whatever is written in it, so it is found again without anything else kept about it.
 */

export const dayNoteTitle = (day: LocalDate): string => isoDate(day);

/** The day of the note called [title]; null when it isn't one of a day. */
export function dayOfNote(title: string): LocalDate | null {
	return /^\d{4}-\d{2}-\d{2}$/.test(title) ? parseIsoDate(title) : null;
}

/** What a note called [title] is called where it is shown: the note of a day by that day, with its year when it isn't [today]'s. */
export function noteName(title: string, today: LocalDate): string {
	const day = dayOfNote(title);
	if (day == null) return title;
	const { year } = partsOf(day);
	return longDay(day) + (year === partsOf(today).year ? '' : ` ${year}`);
}
