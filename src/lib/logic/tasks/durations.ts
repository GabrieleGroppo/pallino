/*
 * How long a task takes, written after "~" ("about"): "~15m", "~1h30" (logic/tasks/Durations.kt). Reading one in a
 * task's text is the shared core's; here is how it is shown and written.
 */

/** "10 min", "1 h 30 min", "2 days". */
export function durationLabel(minutes: number): string {
	if (minutes % (24 * 60) === 0) {
		const d = minutes / (24 * 60);
		return `${d} ${d === 1 ? 'day' : 'days'}`;
	}
	if (minutes >= 60) return `${Math.floor(minutes / 60)} h` + (minutes % 60 !== 0 ? ` ${minutes % 60} min` : '');
	return `${minutes} min`;
}

/** How "~" writes it: "15m", "1h", "1h30". */
export function durationToken(minutes: number): string {
	if (minutes < 60) return `${minutes}m`;
	if (minutes % 60 === 0) return `${minutes / 60}h`;
	return `${Math.floor(minutes / 60)}h${String(minutes % 60).padStart(2, '0')}`;
}

/** The usual durations, offered after "~": the ones that start with what is typed. */
export function durationSuggestions(typed: string): number[] {
	return [15, 30, 60, 120].filter((m) => typed === '' || durationToken(m).toLowerCase().startsWith(typed.toLowerCase()));
}
