/** How long a pomodoro's focus and the break after it last, in minutes (data/settings/PomodoroLengths.kt). */
export interface PomodoroLengths {
	focusMinutes: number;
	breakMinutes: number;
}

export const DEFAULT_POMODORO: PomodoroLengths = { focusMinutes: 25, breakMinutes: 5 };
export const FOCUS_STEP = 5;
export const FOCUS_RANGE = [5, 180] as const;
export const BREAK_RANGE = [1, 60] as const;

/** Lengths chosen in one click, at the top of the page (only the web has them; set in the code, for now). */
export const POMODORO_PRESETS: readonly PomodoroLengths[] = [
	{ focusMinutes: 15, breakMinutes: 3 },
	{ focusMinutes: 25, breakMinutes: 5 },
	{ focusMinutes: 50, breakMinutes: 10 },
	{ focusMinutes: 90, breakMinutes: 15 }
];

const within = (v: number, [min, max]: readonly [number, number]) => Math.min(Math.max(v, min), max);

/** The focus [by] steps of [FOCUS_STEP] minutes longer (or shorter), within its range. */
export function focusBy(l: PomodoroLengths, by: number): PomodoroLengths {
	return { ...l, focusMinutes: within(l.focusMinutes + by * FOCUS_STEP, FOCUS_RANGE) };
}

/** The break [by] minutes longer (or shorter), within its range. */
export function breakBy(l: PomodoroLengths, by: number): PomodoroLengths {
	return { ...l, breakMinutes: within(l.breakMinutes + by, BREAK_RANGE) };
}

/** "25 5", as the phone saves them ("pomodoro"). */
export function encodePomodoro(l: PomodoroLengths): string {
	return `${l.focusMinutes} ${l.breakMinutes}`;
}

/** What [encodePomodoro] wrote; the defaults when nothing (or something unreadable or out of range) is saved. */
export function readPomodoro(value: string | null | undefined): PomodoroLengths {
	const m = /^\s*(\d{1,9})\s+(\d{1,9})\s*$/.exec(value ?? '');
	if (!m) return DEFAULT_POMODORO;
	const [focus, pause] = [Number(m[1]), Number(m[2])];
	if (within(focus, FOCUS_RANGE) !== focus || within(pause, BREAK_RANGE) !== pause) return DEFAULT_POMODORO;
	return { focusMinutes: focus, breakMinutes: pause };
}
