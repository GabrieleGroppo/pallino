import type { SpaceId } from '$lib/data/ids';
import { isoTime, parseIsoTime, timeOfDay, type LocalTime } from '$lib/logic/time';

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
 * The app's theme, chosen in Profile (data/settings/AppTheme.kt since 0.26): its neutral colours and its typefaces, in
 * light and dark alike. Its key is how it is saved; one not known (from a newer version) reads as Pallino.
 * - pallino: paper and cocoa, from the brand's beige and brown; serif titles, Inter.
 * - typewriter: paper and ink, almost black and white; everything in iA Writer Quattro.
 * - you: Material You, the colours of the phone's wallpaper; on a computer, which has none, Pallino's.
 * - dracula: Dracula's night of greys and purple, with its light twin Alucard; JetBrains Mono titles, Inter.
 */
export type AppTheme = 'pallino' | 'typewriter' | 'you' | 'dracula';

export const APP_THEMES: AppTheme[] = ['pallino', 'typewriter', 'you', 'dracula'];

/**
 * The theme saved as [key] (AppTheme.read); without one, Material You for who had turned its switch on before themes
 * ([materialYou], "materialYou"), else Pallino: for Fireworks too, the phone's theme with the spaces' colours on
 * everything, that the web no longer has.
 */
export function readAppTheme(key: string | undefined, materialYou: string | undefined): AppTheme {
	return APP_THEMES.find((t) => t === key) ?? (key == null && materialYou === 'true' ? 'you' : 'pallino');
}

/**
 * The typeface of notes (data/settings/NoteFont.kt): the theme's, unless another is chosen in Profile. One not known
 * reads as the theme's, and so does none.
 */
export type NoteFont = 'theme' | 'system' | 'inter' | 'atkinson' | 'literata' | 'quattro';

export const NOTE_FONTS: NoteFont[] = ['theme', 'system', 'inter', 'atkinson', 'literata', 'quattro'];

/**
 * Every preference the user sets in Profile, and who they are. The keys they are saved under are Android's
 * (`DataEditor.settingsSnapshot`), so a backup moves them between the two; the ones the phone has and the web doesn't stay
 * in their rows as they are.
 */
export interface AppSettings {
	firstName: string;
	lastName: string;
	theme: ThemeMode;
	/** The theme: its colours and typefaces (ui/theme/Themes.kt). */
	appTheme: AppTheme;
	/** The typeface of notes: the theme's, or another. */
	noteFont: NoteFont;
	/** Minutes before a task with a time it reminds of it (0 at its time), or null for none. */
	reminderLead: number | null;
	dayParts: DayParts;
	autoBackup: boolean;
	/** The space what is written goes to, when nothing else says it. */
	currentSpace: SpaceId | null;
	/** Whether this computer shows reminders (asked once, here: the phone keeps its own). */
	webReminders: boolean;
}

export const DEFAULT_SETTINGS: AppSettings = {
	firstName: '',
	lastName: '',
	theme: 'system',
	appTheme: 'pallino',
	noteFont: 'theme',
	reminderLead: 0,
	dayParts: DEFAULT_DAY_PARTS,
	autoBackup: true,
	currentSpace: null,
	webReminders: false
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
		appTheme: s.appTheme,
		// as the versions before themes read them, for a backup restored there
		materialYou: String(s.appTheme === 'you'),
		colour: 'low',
		lowColour: 'true',
		noteFont: s.noteFont,
		reminderLead: s.reminderLead == null ? 'off' : String(s.reminderLead),
		dayParts: encodeDayParts(s.dayParts),
		autoBackup: String(s.autoBackup),
		space: s.currentSpace ?? '',
		webReminders: String(s.webReminders)
	};
}

export function settingsFromRows(rows: Record<string, string>): AppSettings {
	const theme = (rows.theme ?? '').toLowerCase();
	const lead = rows.reminderLead;
	return {
		firstName: rows.user_first ?? '',
		lastName: rows.user_last ?? '',
		theme: theme === 'light' || theme === 'dark' ? theme : 'system',
		appTheme: readAppTheme(rows.appTheme, rows.materialYou),
		noteFont: NOTE_FONTS.find((f) => f === rows.noteFont) ?? 'theme',
		reminderLead: lead === 'off' ? null : lead != null && /^\d+$/.test(lead) ? Number(lead) : 0,
		dayParts: readDayParts(rows.dayParts),
		autoBackup: rows.autoBackup !== 'false',
		currentSpace: rows.space ? (rows.space as SpaceId) : null,
		webReminders: rows.webReminders === 'true'
	};
}
