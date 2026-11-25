import { STOPPED, type PomodoroTimer } from '$lib/data/focus/PomodoroTimer';
import type { PomodoroLengths } from '$lib/data/settings/PomodoroLengths';
import { pad2 } from '$lib/logic/time';

/* Port of logic/focus/Pomodoro.kt. Moments and lengths of time are in milliseconds. */

/** The two parts of a pomodoro: the focus, then the break. */
export type PomodoroPhase = 'focus' | 'break';

/**
 * A pomodoro at one moment: in its [phase], [left] of [length] to go. [endsAt] is when the phase ends, while it runs
 * (null while paused).
 */
export interface PomodoroMoment {
	phase: PomodoroPhase;
	left: number;
	length: number;
	endsAt: number | null;
}

/** The end of a phase: when it comes, and which phase it ends. */
export interface PomodoroEnd {
	phase: PomodoroPhase;
	at: number;
}

const MINUTE = 60_000;
const focusOf = (l: PomodoroLengths) => l.focusMinutes * MINUTE;
const breakOf = (l: PomodoroLengths) => l.breakMinutes * MINUTE;

/** A pomodoro that starts [now], with its focus. */
export function startPomodoro(lengths: PomodoroLengths, now: number): PomodoroTimer {
	return { kind: 'running', startedAt: now, lengths };
}

/** How far into the focus and break the timer is at [now] (never before its start). */
function elapsedAt(t: PomodoroTimer, now: number): number {
	return t.kind === 'running' ? Math.max(0, now - t.startedAt) : t.kind === 'paused' ? t.elapsed : 0;
}

/** Where the pomodoro is at [now]; null when none is going: stopped, or its break is over. */
export function pomodoroAt(t: PomodoroTimer, now: number): PomodoroMoment | null {
	if (t.kind === 'stopped') return null;
	const focus = focusOf(t.lengths);
	const total = focus + breakOf(t.lengths);
	const elapsed = elapsedAt(t, now);
	if (elapsed >= total) return null;
	const phase: PomodoroPhase = elapsed < focus ? 'focus' : 'break';
	const left = (phase === 'focus' ? focus : total) - elapsed;
	return { phase, left, length: phase === 'focus' ? focus : total - focus, endsAt: t.kind === 'running' ? now + left : null };
}

/** Held where it is; a pomodoro whose break is over just stops. */
export function pausePomodoro(t: PomodoroTimer, now: number): PomodoroTimer {
	if (t.kind !== 'running') return t;
	return pomodoroAt(t, now) ? { kind: 'paused', elapsed: elapsedAt(t, now), lengths: t.lengths } : STOPPED;
}

/** Going on from where it was held. */
export function resumePomodoro(t: PomodoroTimer, now: number): PomodoroTimer {
	return t.kind === 'paused' ? { kind: 'running', startedAt: now - t.elapsed, lengths: t.lengths } : t;
}

/** The focus ends now and the break starts (held, if the timer was); skipping the break stops the pomodoro. */
export function skipPomodoro(t: PomodoroTimer, now: number): PomodoroTimer {
	if (t.kind === 'stopped' || pomodoroAt(t, now)?.phase !== 'focus') return STOPPED;
	const focus = focusOf(t.lengths);
	return t.kind === 'running' ? { kind: 'running', startedAt: now - focus, lengths: t.lengths } : { kind: 'paused', elapsed: focus, lengths: t.lengths };
}

function ends(t: PomodoroTimer): PomodoroEnd[] {
	if (t.kind !== 'running') return [];
	const focus = t.startedAt + focusOf(t.lengths);
	return [
		{ phase: 'focus', at: focus },
		{ phase: 'break', at: focus + breakOf(t.lengths) }
	];
}

/** The next end of a phase after [now], while the timer runs: what its alarm is set for. */
export function nextEnd(t: PomodoroTimer, now: number): PomodoroEnd | null {
	return ends(t).find((e) => e.at > now) ?? null;
}

/** The last end of a phase at or before [now], while the timer runs: what an alarm going off announces. */
export function lastEnd(t: PomodoroTimer, now: number): PomodoroEnd | null {
	return ends(t).findLast((e) => e.at <= now) ?? null;
}

/** "24:59" for what is left, rounded up to the second (so the start shows the whole length); "1:29:59" from an hour. */
export function countdownLabel(left: number): string {
	const seconds = Math.floor(Math.max(0, left + 999) / 1000);
	const h = Math.floor(seconds / 3600);
	const m = Math.floor(seconds / 60) % 60;
	const s = seconds % 60;
	return h > 0 ? `${h}:${pad2(m)}:${pad2(s)}` : `${pad2(m)}:${pad2(s)}`;
}
