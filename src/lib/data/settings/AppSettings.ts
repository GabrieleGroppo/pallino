import type { SpaceId } from '$lib/data/ids';
import { isoTime, parseIsoTime, timeOfDay, type LocalTime } from '$lib/logic/time';
import { DEFAULT_POMODORO, encodePomodoro, readPomodoro, type PomodoroLengths } from './PomodoroLengths';

/** A part of the day a task can be written for: "tomorrow morning", "this afternoon", "domani sera". */
export type DayPart = 'Morning' | 'Afternoon' | 'Evening';

export const DAY_PART_ORDER: DayPart[] = ['Morning', 'Afternoon', 'Evening'];

/** The time each [DayPart] gives a task written with no time of its own; changed in Profile. */
export interface DayParts {
	morning: LocalTime;
	afternoon: LocalTime;
	evening: LocalTime;
}

export const DEFAULT_DAY_PARTS: DayParts = {
	morning: timeOfDay(10),
	afternoon: timeOfDay(16),
	evening: timeOfDay(21)
};

export function dayPartAt(parts: DayParts, part: DayPart): LocalTime {
	return part === 'Morning' ? parts.morning : part === 'Afternoon' ? parts.afternoon : parts.evening;
}

/** "10:00 16:00 21:00", as Android saves them ("dayParts"). */
export function encodeDayParts(p: DayParts): string {
	return [p.morning, p.afternoon, p.evening].map(isoTime).join(' ');
}

/** What [encodeDayParts] wrote; the defaults when nothing (or something unreadable) is saved. */
export function readDayParts(value: string | null | undefined): DayParts {
	const times = (value ?? '').trim().split(/\s+/).map(parseIsoTime);
	if (times.length !== 3 || times.some((t) => t == null)) return DEFAULT_DAY_PARTS;
	return { morning: times[0]!, afternoon: times[1]!, evening: times[2]! };
}

/** Light, dark, or whatever the computer uses. */
export type ThemeMode = 'system' | 'light' | 'dark';

/**
 * Every preference the user sets in Profile, and who they are. The keys they are saved under are Android's
 * (`DataEditor.settingsSnapshot`), so a backup moves them between the two.
 */
export interface AppSettings {
	firstName: string;
	lastName: string;
	theme: ThemeMode;
	/** Grey headers, as the app looks; off (High colour, in Profile) brings the space's colour back to them (ui/theme/Theme.kt). */
	lowColour: boolean;
	/** Minutes before a task with a time it reminds of it (0 at its time), or null for none. */
	reminderLead: number | null;
	dayParts: DayParts;
	/** How long the next pomodoro's focus and break last. */
	pomodoro: PomodoroLengths;
	autoBackup: boolean;
	/** The space Add writes to. */
	currentSpace: SpaceId | null;
	/** Whether this computer shows reminders (asked once, here: the phone keeps its own). */
	webReminders: boolean;
	/** Timeline shows the tasks assigned to someone else in the spaces you own (logic/tasks/othersTasks.ts). */
	othersTasks: boolean;
}

export const DEFAULT_SETTINGS: AppSettings = {
	firstName: '',
	lastName: '',
	theme: 'system',
	lowColour: true,
	reminderLead: 0,
	dayParts: DEFAULT_DAY_PARTS,
	pomodoro: DEFAULT_POMODORO,
	autoBackup: true,
	currentSpace: null,
	webReminders: false,
	othersTasks: false
};

/** "GG" for Gabriele Groppo: the avatar in the sidebar and in Profile. */
export function initialsOf(s: AppSettings): string {
	return (s.firstName.slice(0, 1) + s.lastName.slice(0, 1)).toUpperCase() || '?';
}

/** The settings as the key-value rows Android keeps (and a backup carries). */
export function settingsToRows(s: AppSettings): Record<string, string> {
	return {
		user_first: s.firstName,
		user_last: s.lastName,
		theme: s.theme,
		lowColour: String(s.lowColour),
		reminderLead: s.reminderLead == null ? 'off' : String(s.reminderLead),
		dayParts: encodeDayParts(s.dayParts),
		pomodoro: encodePomodoro(s.pomodoro),
		autoBackup: String(s.autoBackup),
		space: s.currentSpace ?? '',
		webReminders: String(s.webReminders),
		othersTasks: String(s.othersTasks)
	};
}

export function settingsFromRows(rows: Record<string, string>): AppSettings {
	const theme = (rows.theme ?? '').toLowerCase();
	const lead = rows.reminderLead;
	return {
		firstName: rows.user_first ?? '',
		lastName: rows.user_last ?? '',
		theme: theme === 'light' || theme === 'dark' ? theme : 'system',
		lowColour: rows.lowColour !== 'false',
		reminderLead: lead === 'off' ? null : lead != null && /^\d+$/.test(lead) ? Number(lead) : 0,
		dayParts: readDayParts(rows.dayParts),
		pomodoro: readPomodoro(rows.pomodoro),
		autoBackup: rows.autoBackup !== 'false',
		currentSpace: rows.space ? (rows.space as SpaceId) : null,
		webReminders: rows.webReminders === 'true',
		othersTasks: rows.othersTasks === 'true'
	};
}
