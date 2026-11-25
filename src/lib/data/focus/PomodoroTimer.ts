import type { PomodoroLengths } from '$lib/data/settings/PomodoroLengths';

/**
 * The pomodoro on this computer: a focus, then its break (data/focus/PomodoroTimer.kt). Kept as absolute times
 * (milliseconds), so it goes on while the app is closed and says the same when it opens again; the rules over it are in
 * logic/focus.
 */
export type PomodoroTimer =
	/** None going: the page offers to start one. */
	| { kind: 'stopped' }
	/** Going since [startedAt] (its focus started then, its break follows), with the [lengths] it was started with. */
	| { kind: 'running'; startedAt: number; lengths: PomodoroLengths }
	/** Held [elapsed] milliseconds into the focus and break, waiting to go on. */
	| { kind: 'paused'; elapsed: number; lengths: PomodoroLengths };

export const STOPPED: PomodoroTimer = { kind: 'stopped' };
