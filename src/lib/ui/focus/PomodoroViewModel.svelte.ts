import type { AppContainer } from '$lib/app/AppContainer';
import { STOPPED, type PomodoroTimer } from '$lib/data/focus/PomodoroTimer';
import { breakBy, DEFAULT_POMODORO, focusBy, type PomodoroLengths } from '$lib/data/settings/PomodoroLengths';
import { pausePomodoro, pomodoroAt, resumePomodoro, skipPomodoro, startPomodoro, type PomodoroPhase } from '$lib/logic/focus/pomodoro';

export interface PomodoroUiState {
	loaded: boolean;
	/** Those set for the next pomodoro: one that is going keeps the lengths it was started with. */
	lengths: PomodoroLengths;
	/** The focus or the break going on; null when no pomodoro is. */
	phase: PomodoroPhase | null;
	/** What is left of the phase, in milliseconds; with none going, the whole focus to come. */
	left: number;
	length: number;
	running: boolean;
	/** When the phase ends, while it runs. */
	endsAt: number | null;
}

/** A focus, then a break, timed on this computer (ui/focus/PomodoroViewModel.kt): for its page, and for the sidebar. */
export class PomodoroViewModel {
	uiState = $state.raw<PomodoroUiState>({ loaded: false, lengths: DEFAULT_POMODORO, phase: null, left: 0, length: 0, running: false, endsAt: null });

	private timer: PomodoroTimer = STOPPED;
	private lengths: PomodoroLengths | null = null;
	private tick: ReturnType<typeof setTimeout> | undefined;
	private readonly stops: (() => void)[] = [];

	constructor(private readonly app: AppContainer) {
		this.stops.push(
			app.pomodoro.observeTimer().subscribe((t) => {
				this.timer = t;
				this.show();
			}),
			app.settings.observeSettings().subscribe((s) => {
				this.lengths = s.pomodoro;
				this.show();
			})
		);
		// a tab in the background is told the time late: back in front, it says the right one at once
		const visible = () => this.show();
		document.addEventListener('visibilitychange', visible);
		this.stops.push(() => document.removeEventListener('visibilitychange', visible));
	}

	dispose() {
		clearTimeout(this.tick);
		this.stops.forEach((s) => s());
	}

	private show() {
		clearTimeout(this.tick);
		const now = this.app.clock.nowMs();
		const moment = pomodoroAt(this.timer, now);
		const lengths = this.lengths ?? DEFAULT_POMODORO;
		const focus = lengths.focusMinutes * 60_000;
		this.uiState = moment
			? { loaded: true, lengths, phase: moment.phase, left: moment.left, length: moment.length, running: moment.endsAt != null, endsAt: moment.endsAt }
			: { loaded: this.lengths != null, lengths, phase: null, left: focus, length: focus, running: false, endsAt: null };
		// up to the next whole second left, when the countdown changes (and the break follows the focus)
		if (moment?.endsAt != null) this.tick = setTimeout(() => this.show(), moment.left % 1000 || 1000);
	}

	start() {
		this.app.pomodoro.setTimer(startPomodoro(this.lengths ?? DEFAULT_POMODORO, this.app.clock.nowMs()));
	}

	pause() {
		this.app.pomodoro.setTimer(pausePomodoro(this.app.pomodoro.getTimer(), this.app.clock.nowMs()));
	}

	resume() {
		const now = this.app.clock.nowMs();
		// going on in the break: its focus ended before, and was said then
		this.app.pomodoro.announced(now);
		this.app.pomodoro.setTimer(resumePomodoro(this.app.pomodoro.getTimer(), now));
	}

	/** Ends the focus now (the break starts), or the break (the pomodoro is over). */
	skip() {
		const now = this.app.clock.nowMs();
		// who ends the focus needn't be told that it is over
		this.app.pomodoro.announced(now);
		this.app.pomodoro.setTimer(skipPomodoro(this.app.pomodoro.getTimer(), now));
	}

	stop() {
		this.app.pomodoro.setTimer(STOPPED);
	}

	/** The focus [by] steps longer (negative: shorter). */
	changeFocus(by: number) {
		return this.app.settings.update((s) => ({ ...s, pomodoro: focusBy(s.pomodoro, by) }));
	}

	/** Lengths of a preset, both at once. */
	setLengths(l: PomodoroLengths) {
		return this.app.settings.update((s) => ({ ...s, pomodoro: { focusMinutes: l.focusMinutes, breakMinutes: l.breakMinutes } }));
	}

	/** The break [by] minutes longer (negative: shorter). */
	changeBreak(by: number) {
		return this.app.settings.update((s) => ({ ...s, pomodoro: breakBy(s.pomodoro, by) }));
	}
}
