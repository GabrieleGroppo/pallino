import { afterEach, expect, it, vi } from 'vitest';
import type { AppContainer } from '$lib/app/AppContainer';
import { StateFlow } from '$lib/data/Flow';
import type { SpaceId, TaskId } from '$lib/data/ids';
import { DEFAULT_SETTINGS } from '$lib/data/settings/AppSettings';
import { emptyTask, type Task } from '$lib/data/tasks/Task';
import { activeCore } from '$lib/logic/add/activeCore.svelte';
import { kotlinCore } from '$lib/logic/add/kotlinCore';
import { webCore } from '$lib/logic/add/TaskCore';
import { dateOfMoment, parseIsoDateTime } from '$lib/logic/time';
import { startReminders } from './reminders';

afterEach(() => {
	activeCore.use(webCore);
	vi.useRealTimers();
	vi.unstubAllGlobals();
});

it('only the leader rings, respects revocation and reassignment and never replays on restart', () => {
	const start = parseIsoDateTime('2026-12-19T13:00')!;
	vi.useFakeTimers();
	vi.setSystemTime(dateOfMoment(start));
	activeCore.use(kotlinCore);
	const shown: string[] = [];
	class Notification {
		static permission = 'granted';
		constructor(title: string) { shown.push(title); }
	}
	vi.stubGlobal('Notification', Notification);
	const settings = new StateFlow({ ...DEFAULT_SETTINGS, webReminders: true });
	const tasks = new StateFlow<Task[]>(Array.from({ length: 7 }, (_, i) => ({
		...emptyTask('s' as SpaceId), id: String(i) as TaskId, title: 'T' + i,
		reminders: [{ kind: 'at', time: start + i }, { kind: 'at', time: start + i }]
	})));
	function tab(db: { isLeader: boolean }) {
		return startReminders({ db, settings: { observeSettings: () => settings }, tasks: { observeTasks: () => tasks } } as unknown as AppContainer);
	}
	const a = { isLeader: true };
	const b = { isLeader: false };
	const stopA = tab(a);
	const stopB = tab(b);
	const minute = () => vi.advanceTimersByTime(60_000);
	minute();
	expect(shown).toEqual(['T1']);
	a.isLeader = false;
	b.isLeader = true;
	tasks.value = tasks.value.map(t => t.title === 'T2' ? { ...t, who: 'Luca' } : t);
	minute();
	Notification.permission = 'denied';
	minute();
	Notification.permission = 'granted';
	settings.value = { ...settings.value, webReminders: false };
	minute();
	settings.value = { ...settings.value, webReminders: true };
	minute();
	expect(shown).toEqual(['T1', 'T5']);
	stopA();
	stopB();
	const stop = tab(b);
	minute();
	stop();
	expect(shown).toEqual(['T1', 'T5', 'T6']);
	expect(activeCore.current).toBe(kotlinCore);
});
