import type { AppContainer } from '$lib/app/AppContainer';
import { STOPPED, type PomodoroTimer } from '$lib/data/focus/PomodoroTimer';
import { lastEnd, nextEnd, type PomodoroPhase } from '$lib/logic/focus/pomodoro';

/*
 * The end of a pomodoro's focus and of its break (notify/PomodoroAlarms.kt), said while Pallino is open in some tab: by a
 * notification where they are allowed, and by a message in the app. With the browser closed nothing rings: that needs Web
 * Push (phase 4), as the reminders do.
 */

/** An end missed while the computer slept is still announced when it wakes, if it is this recent. */
const KEPT_WHEN_MISSED = 30 * 60_000;
/** setTimeout's longest wait is 24 days; a sleeping computer stops it anyway, so it is never trusted for this long. */
const LONGEST_WAIT = 60_000;

const WORDS: Record<PomodoroPhase, { title: string; body: string }> = {
	focus: { title: 'Time for a break', body: 'The focus is over.' },
	break: { title: 'Break over', body: 'Ready for the next pomodoro.' }
};

export function startPomodoroEnds(app: AppContainer, say: (title: string) => void): () => void {
	let timer: PomodoroTimer = STOPPED;
	let wait: ReturnType<typeof setTimeout> | undefined;

	function ring() {
		const now = app.clock.nowMs();
		const end = lastEnd(timer, now);
		// one tab says it, whichever holds the database
		if (end && app.db.isLeader && end.at > app.pomodoro.announcedUntil() && now - end.at <= KEPT_WHEN_MISSED) {
			app.pomodoro.announced(end.at);
			const { title, body } = WORDS[end.phase];
			say(title);
			if (typeof Notification !== 'undefined' && Notification.permission === 'granted') {
				// one notification: the break's end takes the place of the focus's
				const n = new Notification(title, { body, tag: 'pomodoro', icon: '/icons/icon-192.png' });
				n.onclick = () => {
					window.focus();
					n.close();
				};
			}
		}
		schedule();
	}

	function schedule() {
		clearTimeout(wait);
		const now = app.clock.nowMs();
		const next = nextEnd(timer, now);
		if (next) wait = setTimeout(ring, Math.min(next.at - now, LONGEST_WAIT));
	}

	const stop = app.pomodoro.observeTimer().subscribe((t) => {
		timer = t;
		// at the start of the app too: an end that came a moment ago, with the app closed
		ring();
	});
	// the tab that had to say it has closed: this one has its place
	const stopLeader = app.db.onLeader(ring);
	const visible = () => ring();
	document.addEventListener('visibilitychange', visible);
	return () => {
		clearTimeout(wait);
		stop();
		stopLeader();
		document.removeEventListener('visibilitychange', visible);
	};
}
