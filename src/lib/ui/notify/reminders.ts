import type { AppContainer } from '$lib/app/AppContainer';
import { DEFAULT_SETTINGS, type AppSettings } from '$lib/data/settings/AppSettings';
import type { ReminderCore } from '$lib/logic/core/TaskCore';
import { loadTaskCore } from '$lib/logic/core/sharedCore';
import { reminderWindow } from '$lib/logic/tasks/reminderWindow';

/*
 * Reminders while Pallino is open (docs/WEB.md, phase 2): the Notification API, from the leader tab only, so two
 * tabs don't both ring. The ones that go off with the browser closed need Web Push from the server (phase 4).
 */

const CHECK_MS = 20_000;

export function startReminders(app: AppContainer): () => void {
	if (typeof Notification === 'undefined') return () => {};
	// the times come from the shared core: nothing rings before it is here
	let stopped = false;
	let stop = () => {};
	loadTaskCore().then(
		(core) => {
			if (!stopped) stop = watchReminders(app, core.reminders);
		},
		() => {
			// not loaded: the shell says so; nothing rings in this tab
		}
	);
	return () => {
		stopped = true;
		stop();
	};
}

function watchReminders(app: AppContainer, core: ReminderCore): () => void {
	let dueIn = reminderWindow([]);
	let settings: AppSettings = DEFAULT_SETTINGS;
	// what went off before this start isn't shown again
	let since = Date.now();
	// the tasks are read only while reminders are on here: an app that doesn't ring doesn't load every task to start
	let stopTasks: (() => void) | null = null;
	const stopSettings = app.settings.observeSettings().subscribe((v) => {
		settings = v;
		if (v.webReminders && !stopTasks) stopTasks = app.tasks.observeTasks().subscribe(tasks => (dueIn = reminderWindow(tasks)));
		else if (!v.webReminders && stopTasks) {
			stopTasks();
			stopTasks = null;
			dueIn = reminderWindow([]);
		}
	});

	const check = () => {
		const now = Date.now();
		if (!settings.webReminders || Notification.permission !== 'granted' || !app.db.isLeader) {
			since = now;
			return;
		}
		const due = dueIn(core, settings.reminderLead, since, now);
		since = now;
		for (const t of due) {
			// one notification per task: a new one replaces the one before
			new Notification(t.title, { body: t.time ? `${t.time}${t.desc ? ` · ${t.desc}` : ''}` : t.desc || 'Reminder', tag: t.id, icon: '/icons/icon-192.png' });
		}
	};
	const timer = setInterval(check, CHECK_MS);
	return () => {
		clearInterval(timer);
		stopSettings();
		stopTasks?.();
	};
}

/** Asks for the permission, when the user turns reminders on here (never at start). */
export async function askNotificationPermission(): Promise<boolean> {
	if (typeof Notification === 'undefined') return false;
	if (Notification.permission === 'granted') return true;
	if (Notification.permission === 'denied') return false;
	return (await Notification.requestPermission()) === 'granted';
}
