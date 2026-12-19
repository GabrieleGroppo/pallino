import type { DayParts } from '$lib/data/settings/AppSettings';
import type { LocalDateTime } from '../time';
import { webReminders, type ReminderCore } from '../tasks/reminders';
import { webRecurrence, type RecurrenceCore } from '../tasks/recurrence';
import { TaskParse } from '../tasks/TaskLanguage';

/** Structural contract: only the public fields, edits and toTask(), never a database handle. */
export type ParsedTask = Pick<TaskParse, keyof TaskParse>;

export interface TaskCore {
	readonly name: string;
	readonly recurrence: RecurrenceCore;
	readonly reminders: ReminderCore;
	parse(text: string, places: string[], now: LocalDateTime, dayParts?: DayParts): ParsedTask;
}

export const webCore: TaskCore = {
	name: 'TypeScript',
	recurrence: webRecurrence,
	reminders: webReminders,
	parse: (text, places, now, dayParts) => new TaskParse(text, places, now, dayParts)
};
