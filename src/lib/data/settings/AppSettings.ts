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
 * How much of a space's colour the app shows, as its theme says (data/settings/ColourMode.kt since 0.26): low, grey
 * headers with the space's colour on its name, its dots and the main buttons; extra, the theme Fireworks: headers in
 * the space's colour, and the notes too (their cards and an open note) on a soft gradient of their space's tint.
 */
export type ColourMode = 'low' | 'extra';

/**
 * The app's theme, chosen in Profile (data/settings/AppTheme.kt since 0.26): its neutral colours and its typefaces, in
 * light and dark alike. Its key is how it is saved; one not known (from a newer version) reads as Pallino.
 * - pallino: paper and cocoa, from the brand's beige and brown; serif titles, Inter.
 * - typewriter: paper and ink, almost black and white; everything in iA Writer Quattro.
 * - you: Material You, the colours of the phone's wallpaper; on a computer, which has none, Pallino's.
 * - fireworks: Pallino with every space's colour let loose (what extra high colour was).
 * - dracula: Dracula's night of greys and purple, with its light twin Alucard; JetBrains Mono titles, Inter.
 */
export type AppTheme = 'pallino' | 'typewriter' | 'you' | 'fireworks' | 'dracula';

export const APP_THEMES: AppTheme[] = ['pallino', 'typewriter', 'you', 'fireworks', 'dracula'];

/** How much of the spaces' colours [theme] shows: all of them in Fireworks, else low colour. */
export function colourOf(theme: AppTheme): ColourMode {
	return theme === 'fireworks' ? 'extra' : 'low';
}

/**
 * The theme saved as [key] (AppTheme.read); without one, Material You for who had turned its switch on before themes
 * ([materialYou], "materialYou"), else Pallino. Pallino in extra high colour ([colour], the "colour" of before) is
 * Fireworks; high colour, a choice of the versions before, is low now.
 */
export function readAppTheme(key: string | undefined, materialYou: string | undefined, colour: string | undefined): AppTheme {
	const theme = APP_THEMES.find((t) => t === key) ?? (key == null && materialYou === 'true' ? 'you' : 'pallino');
	return theme === 'pallino' && colour === 'extra' ? 'fireworks' : theme;
}

/**
 * The typeface of notes (data/settings/NoteFont.kt): the theme's, unless another is chosen in Profile. One not known
 * reads as the theme's, and so does none.
 */
export type NoteFont = 'theme' | 'system' | 'inter' | 'atkinson' | 'literata' | 'quattro';

export const NOTE_FONTS: NoteFont[] = ['theme', 'system', 'inter', 'atkinson', 'literata', 'quattro'];

/**
 * How Notes, its archive and the templates lay their notes out (data/settings/NotesLayout.kt): cards in a grid, or one
 * note per row. One not known (from a newer version) reads as the grid.
 */
export type NotesLayout = 'grid' | 'list';


/**
 * Every preference the user sets in Profile, and who they are. The keys they are saved under are Android's
 * (`DataEditor.settingsSnapshot`), so a backup moves them between the two.
 */
export interface AppSettings {
	firstName: string;
	lastName: string;
	theme: ThemeMode;
	/** The theme: its colours and typefaces; Fireworks brings the spaces' colours back (ui/theme/Themes.kt). */
	appTheme: AppTheme;
	/** The typeface of notes: the theme's, or another. */
	noteFont: NoteFont;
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
	/** The eye on Timeline (0.27): the day of every space, whatever space or project is chosen; kept. */
	timelineShowAll: boolean;
	notesLayout: NotesLayout;
	/**
	 * AI off, on the phone (OnDevice: here it is as off, a computer hasn't the phone's model) or in the cloud with the
	 * user's key: one choice for every step (data/ai/AiMode.kt, "aiMode").
	 */
	aiMode: AiMode;
	/** Every task written on Add is tidied by AI once it is saved, not only with Tidy (Android's "tidyOnSave"). */
	tidyOnSave: boolean;
	/**
	 * When the AI reads a task's day, time, deadline, priority or place unlike the rules of Add, its reading is the one
	 * kept as the task is saved; off, the task stays as the rules read it, and its title as written ("tidyAiWins").
	 */
	tidyAiWins: boolean;
}

export const DEFAULT_SETTINGS: AppSettings = {
	firstName: '',
	lastName: '',
	theme: 'system',
	appTheme: 'pallino',
	noteFont: 'theme',
	reminderLead: 0,
	dayParts: DEFAULT_DAY_PARTS,
	pomodoro: DEFAULT_POMODORO,
	autoBackup: true,
	currentSpace: null,
	webReminders: false,
	othersTasks: false,
	timelineShowAll: false,
	notesLayout: 'grid',
	aiMode: 'Off',
	tidyOnSave: false,
	tidyAiWins: false
};

export type AiMode = 'Off' | 'OnDevice' | 'Cloud';

/** The steps AI does on the phone (data/ai/AiStep.kt): with AI in the cloud, all of them are there. */
const AI_STEPS = ['TaskExtraction', 'PhotoText', 'TaskTidy'];

/**
 * The choice saved as [value]. Without one, as earlier versions left their settings (AiMode.read): any step sent to
 * the cloud ([cloudSteps], names joined by commas) is the cloud, AI extraction or tidying every task saved is the
 * phone, else off.
 */
export function readAiMode(value: string | undefined, extractionMode: string | undefined, cloudSteps: string | undefined, tidyOnSave: boolean): AiMode {
	if (value === 'Off' || value === 'OnDevice' || value === 'Cloud') return value;
	if ((cloudSteps ?? '').split(',').some((s) => AI_STEPS.includes(s))) return 'Cloud';
	if (extractionMode === 'Ai' || extractionMode === 'LocalAi' || tidyOnSave) return 'OnDevice';
	return 'Off';
}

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
		colour: colourOf(s.appTheme),
		lowColour: String(colourOf(s.appTheme) === 'low'),
		noteFont: s.noteFont,
		reminderLead: s.reminderLead == null ? 'off' : String(s.reminderLead),
		dayParts: encodeDayParts(s.dayParts),
		pomodoro: encodePomodoro(s.pomodoro),
		autoBackup: String(s.autoBackup),
		space: s.currentSpace ?? '',
		webReminders: String(s.webReminders),
		othersTasks: String(s.othersTasks),
		timelineShowAll: String(s.timelineShowAll),
		notesLayout: s.notesLayout,
		aiMode: s.aiMode,
		// as earlier versions read it, for a backup restored there
		extractionMode: s.aiMode === 'Off' ? 'Rules' : 'Ai',
		aiCloudSteps: s.aiMode === 'Cloud' ? AI_STEPS.join(',') : '',
		tidyOnSave: String(s.tidyOnSave),
		tidyAiWins: String(s.tidyAiWins)
	};
}

export function settingsFromRows(rows: Record<string, string>): AppSettings {
	const theme = (rows.theme ?? '').toLowerCase();
	const lead = rows.reminderLead;
	return {
		firstName: rows.user_first ?? '',
		lastName: rows.user_last ?? '',
		theme: theme === 'light' || theme === 'dark' ? theme : 'system',
		appTheme: readAppTheme(rows.appTheme, rows.materialYou, rows.colour),
		noteFont: NOTE_FONTS.find((f) => f === rows.noteFont) ?? 'theme',
		reminderLead: lead === 'off' ? null : lead != null && /^\d+$/.test(lead) ? Number(lead) : 0,
		dayParts: readDayParts(rows.dayParts),
		pomodoro: readPomodoro(rows.pomodoro),
		autoBackup: rows.autoBackup !== 'false',
		currentSpace: rows.space ? (rows.space as SpaceId) : null,
		webReminders: rows.webReminders === 'true',
		othersTasks: rows.othersTasks === 'true',
		timelineShowAll: rows.timelineShowAll === 'true',
		notesLayout: rows.notesLayout === 'list' ? 'list' : 'grid',
		aiMode: readAiMode(rows.aiMode, rows.extractionMode, rows.aiCloudSteps, rows.tidyOnSave === 'true'),
		tidyOnSave: rows.tidyOnSave === 'true',
		tidyAiWins: rows.tidyAiWins === 'true'
	};
}
