import { StateFlow, type Flow } from '$lib/data/Flow';
import { encodePomodoro, readPomodoro } from '$lib/data/settings/PomodoroLengths';
import type { PomodoroRepository } from '../PomodoroRepository';
import { STOPPED, type PomodoroTimer } from '../PomodoroTimer';

const TIMER = 'pallino.pomodoro';
const ANNOUNCED = 'pallino.pomodoro.announced';

/** "running 1795620000000 25 5", "paused 600000 25 5", or nothing. */
export function encodeTimer(t: PomodoroTimer): string {
	switch (t.kind) {
		case 'stopped':
			return '';
		case 'running':
			return `running ${t.startedAt} ${encodePomodoro(t.lengths)}`;
		case 'paused':
			return `paused ${t.elapsed} ${encodePomodoro(t.lengths)}`;
	}
}

/** What [encodeTimer] wrote; anything else is no timer. */
export function readTimer(value: string | null | undefined): PomodoroTimer {
	const m = /^(running|paused) (\d{1,15}) (\d+ \d+)$/.exec(value ?? '');
	if (!m) return STOPPED;
	const at = Number(m[2]);
	const lengths = readPomodoro(m[3]);
	return m[1] === 'running' ? { kind: 'running', startedAt: at, lengths } : { kind: 'paused', elapsed: at, lengths };
}

/** In this browser's localStorage, whose changes reach the other tabs by themselves. */
export class BrowserPomodoroRepository implements PomodoroRepository {
	private readonly timer = new StateFlow<PomodoroTimer>(STOPPED, (a, b) => encodeTimer(a) === encodeTimer(b));
	/** For a window that keeps nothing. */
	private announcedHere = 0;

	constructor() {
		this.timer.value = readTimer(this.read(TIMER));
		if (typeof window === 'undefined') return;
		window.addEventListener('storage', (e) => {
			// null: everything was cleared
			if (e.key === TIMER || e.key === null) this.timer.value = readTimer(this.read(TIMER));
		});
	}

	observeTimer(): Flow<PomodoroTimer> {
		return this.timer;
	}

	getTimer(): PomodoroTimer {
		return this.timer.value;
	}

	setTimer(timer: PomodoroTimer): void {
		this.write(TIMER, encodeTimer(timer));
		this.timer.value = timer;
	}

	announcedUntil(): number {
		return Math.max(this.announcedHere, Number(this.read(ANNOUNCED)) || 0);
	}

	announced(end: number): void {
		this.announcedHere = end;
		this.write(ANNOUNCED, String(end));
	}

	private read(key: string): string | null {
		try {
			return localStorage.getItem(key);
		} catch {
			return null;
		}
	}

	private write(key: string, value: string) {
		try {
			if (value) localStorage.setItem(key, value);
			else localStorage.removeItem(key);
		} catch {
			// a private window: it holds until the tab closes
		}
	}
}
