import { mondayOf, type LocalDate } from '$lib/logic/time';

/** The days a task is most often moved to; the weekend's and the week's only when they aren't tomorrow already. */
export function daysOffered(today: LocalDate): { label: string; day: LocalDate }[] {
	const monday = mondayOf(today) + 7;
	const saturday = today === monday - 1 ? monday + 5 : monday - 2;
	return [
		{ label: 'Today', day: today },
		{ label: 'Tomorrow', day: today + 1 },
		...(saturday > today + 1 ? [{ label: 'Saturday', day: saturday }] : []),
		...(monday > today + 1 ? [{ label: 'Monday', day: monday }] : [])
	];
}
