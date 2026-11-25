import type { Flow } from '$lib/data/Flow';
import type { PomodoroTimer } from './PomodoroTimer';

/**
 * The pomodoro going on this computer, kept so that it outlasts the app being closed, and the same in every tab. It
 * belongs to the computer: it is not in backups and not synced.
 */
export interface PomodoroRepository {
	/** The timer as it is, then each change, also from another tab. */
	observeTimer(): Flow<PomodoroTimer>;
	getTimer(): PomodoroTimer;
	/** Takes the place of the timer, whole; if it can't be kept in this browser, it still holds until the tab closes. */
	setTimer(timer: PomodoroTimer): void;
	/** The end (milliseconds) announced last by any tab: each rings once. */
	announcedUntil(): number;
	announced(end: number): void;
}
