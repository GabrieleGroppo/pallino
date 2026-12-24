import { mondayOf, type LocalDate } from '$lib/logic/time';
import { monthOf } from './sections';

/* What the list of the notes is divided by; the Android app, which had the same, shows cards with their day. */

/** When notes were last written: what they are divided by. [month] is only of those before this week. */
export interface NoteWhen {
	key: string;
	time: 'today' | 'yesterday' | 'thisWeek' | 'month' | /** From before it was kept. */ 'unknown';
	month: number | null;
}

export function noteWhen(day: LocalDate | null, today: LocalDate): NoteWhen {
	const at = (time: NoteWhen['time'], month: number | null = null): NoteWhen => ({ key: time + (month ?? ''), time, month });
	if (day == null) return at('unknown');
	if (day >= today) return at('today');
	if (day === today - 1) return at('yesterday');
	if (day >= mondayOf(today)) return at('thisWeek');
	return at('month', monthOf(day));
}
