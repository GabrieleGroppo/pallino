import { describe, expect, it } from 'vitest';
import { encodeTimer, readTimer } from '$lib/data/focus/local/BrowserPomodoroRepository';
import { STOPPED } from '$lib/data/focus/PomodoroTimer';
import { breakBy, DEFAULT_POMODORO, encodePomodoro, focusBy, readPomodoro } from '$lib/data/settings/PomodoroLengths';
import { countdownLabel, lastEnd, nextEnd, pausePomodoro, pomodoroAt, resumePomodoro, skipPomodoro, startPomodoro } from './pomodoro';

// the cases of PomodoroTest.kt: a pomodoro's focus, then its break, worked out from when it started
const start = Date.UTC(2026, 10, 23, 9);
const lengths = { focusMinutes: 25, breakMinutes: 5 };
const running = startPomodoro(lengths, start);
const min = (m: number) => m * 60_000;
const at = (m: number, s = 0) => start + min(m) + s * 1000;

describe('a pomodoro', () => {
	it('has the focus first, then the break, then nothing', () => {
		expect(pomodoroAt(running, start)).toEqual({ phase: 'focus', left: min(25), length: min(25), endsAt: at(25) });
		expect(pomodoroAt(running, at(10))).toEqual({ phase: 'focus', left: min(15), length: min(25), endsAt: at(25) });
		expect(pomodoroAt(running, at(25))).toEqual({ phase: 'break', left: min(5), length: min(5), endsAt: at(30) });
		expect(pomodoroAt(running, at(29, 59))).toEqual({ phase: 'break', left: 1000, length: min(5), endsAt: at(30) });
		expect(pomodoroAt(running, at(30))).toBeNull();
		expect(pomodoroAt(STOPPED, start)).toBeNull();
	});

	it('shows the whole focus with a clock set back before the start', () => {
		expect(pomodoroAt(running, start - min(3))?.left).toBe(min(25));
	});

	it('holds where it was once paused, and goes on from there', () => {
		const paused = pausePomodoro(running, at(10));
		expect(paused).toEqual({ kind: 'paused', elapsed: min(10), lengths });
		// an hour later, still 15 minutes of focus left, and no end to ring for
		expect(pomodoroAt(paused, at(70))).toEqual({ phase: 'focus', left: min(15), length: min(25), endsAt: null });
		expect(nextEnd(paused, at(70))).toBeNull();
		const resumed = resumePomodoro(paused, at(70));
		expect(pomodoroAt(resumed, at(70))).toEqual({ phase: 'focus', left: min(15), length: min(25), endsAt: at(85) });
		expect(nextEnd(resumed, at(70))).toEqual({ phase: 'focus', at: at(85) });
	});

	it('stops when paused after its break', () => {
		expect(pausePomodoro(running, at(31))).toEqual(STOPPED);
		expect(pausePomodoro(STOPPED, at(1))).toEqual(STOPPED);
		expect(resumePomodoro(running, at(3))).toEqual(running);
	});

	it('starts the break now with its focus skipped, and stops with its break skipped', () => {
		const skipped = skipPomodoro(running, at(10));
		expect(pomodoroAt(skipped, at(10))).toEqual({ phase: 'break', left: min(5), length: min(5), endsAt: at(15) });
		expect(skipPomodoro(skipped, at(12))).toEqual(STOPPED);
		// held, the break waits whole
		const held = skipPomodoro(pausePomodoro(running, at(10)), at(20));
		expect(held).toEqual({ kind: 'paused', elapsed: min(25), lengths });
		expect(pomodoroAt(held, at(40))).toEqual({ phase: 'break', left: min(5), length: min(5), endsAt: null });
		expect(skipPomodoro(held, at(41))).toEqual(STOPPED);
		expect(skipPomodoro(STOPPED, at(1))).toEqual(STOPPED);
	});

	it('has its alarm for the next end, and announces the last one', () => {
		expect(nextEnd(running, start)).toEqual({ phase: 'focus', at: at(25) });
		expect(lastEnd(running, at(24, 59))).toBeNull();
		expect(lastEnd(running, at(25))).toEqual({ phase: 'focus', at: at(25) });
		expect(nextEnd(running, at(25))).toEqual({ phase: 'break', at: at(30) });
		expect(lastEnd(running, at(45))).toEqual({ phase: 'break', at: at(30) });
		expect(nextEnd(running, at(30))).toBeNull();
		expect(nextEnd(STOPPED, start)).toBeNull();
		expect(lastEnd(STOPPED, at(40))).toBeNull();
	});

	it('counts down rounding up to the second', () => {
		expect(countdownLabel(min(25))).toBe('25:00');
		expect(countdownLabel(min(25) - 200)).toBe('25:00');
		expect(countdownLabel(min(25) - 1000)).toBe('24:59');
		expect(countdownLabel(1)).toBe('00:01');
		expect(countdownLabel(0)).toBe('00:00');
		expect(countdownLabel(min(90))).toBe('1:30:00');
	});
});

// the cases of PomodoroLengthsPersistenceTest.kt
describe('its lengths', () => {
	it('are the defaults when nothing readable is saved', () => {
		for (const v of [null, '', '25', '25 5 5', '0 5', '25 0', '200 5', '25 61', 'a b']) expect(readPomodoro(v)).toEqual(DEFAULT_POMODORO);
		expect(readPomodoro(encodePomodoro({ focusMinutes: 50, breakMinutes: 10 }))).toEqual({ focusMinutes: 50, breakMinutes: 10 });
	});

	it('stay within the range', () => {
		expect(focusBy(DEFAULT_POMODORO, 1).focusMinutes).toBe(30);
		expect(focusBy({ focusMinutes: 5, breakMinutes: 5 }, -1).focusMinutes).toBe(5);
		expect(focusBy({ focusMinutes: 180, breakMinutes: 5 }, 1).focusMinutes).toBe(180);
		expect(breakBy(DEFAULT_POMODORO, 1).breakMinutes).toBe(6);
		expect(breakBy({ focusMinutes: 25, breakMinutes: 1 }, -1).breakMinutes).toBe(1);
		expect(breakBy({ focusMinutes: 25, breakMinutes: 60 }, 1).breakMinutes).toBe(60);
	});
});

describe('the timer kept in the browser', () => {
	it('is read back as it was, and anything else is none', () => {
		for (const t of [STOPPED, running, pausePomodoro(running, at(10))]) expect(readTimer(encodeTimer(t))).toEqual(t);
		for (const v of [null, '', 'running', 'running x 25 5', 'paused -5 25 5', '{}']) expect(readTimer(v)).toEqual(STOPPED);
	});
});
