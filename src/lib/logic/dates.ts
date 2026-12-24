import type { Task } from '$lib/data/tasks/Task';
import { dateLabel, type LocalDate } from './time';

/* Port of logic/Dates.kt. */

/** "No date", "Overdue", "Today", "Tomorrow", or the date. */
export function dayLabel(date: LocalDate | null, today: LocalDate): string {
	if (date == null) return 'No date';
	if (date < today) return 'Overdue';
	if (date === today) return 'Today';
	if (date === today + 1) return 'Tomorrow';
	return dateLabel(date);
}

/** When a task is due, as one line ("Today, 5:30 PM", "Fri 30 Oct"), or null when it has no date or time. */
export function whenLabel(t: Task, today: LocalDate): string | null {
	if (t.day == null) return t.time || null;
	return dayLabel(t.day, today) + (t.time ? `, ${t.time}` : '');
}

/** A task's deadline, as one line ("Fri 30 Oct", "Fri 30 Oct, 5:00 PM"), or null when it has none. */
export function deadlineLabel(t: Task): string | null {
	return t.deadline == null ? null : dateLabel(t.deadline) + (t.deadlineTime ? `, ${t.deadlineTime}` : '');
}
