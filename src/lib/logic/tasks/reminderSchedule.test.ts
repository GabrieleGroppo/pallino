import { afterEach, describe, expect, it, vi } from 'vitest';
import contract from '../../../../core/contracts/reminders.json';
import type { SpaceId, TaskId } from '$lib/data/ids';
import { emptyTask, type Task } from '$lib/data/tasks/Task';
import { activeCore, withTaskCore } from '../add/activeCore.svelte';
import { kotlinCore } from '../add/kotlinCore';
import { webCore } from '../add/TaskCore';
import { dateOf, dateOfMoment, isoDateTime, parseIsoDate, parseIsoDateTime } from '../time';
import { reminderWindow } from './reminderWindow';
import { alarms } from './reminders';
import { completeOccurrence } from './completion';

const space = 'test' as SpaceId;
const task = (id: string, extra: Partial<Task>): Task =>
	({ ...emptyTask(space), id: id as TaskId, title: id, ...extra });

afterEach(() => activeCore.use(webCore));

describe.each([webCore, kotlinCore])('$name schedules', core => {
	it.each(contract.cases)('$name', c => {
		const t = task('t', {
			day: parseIsoDate(c.day), time: c.time ?? '', who: c.who ?? '', done: c.done ?? false,
			deadline: parseIsoDate(c.deadline), deadlineTime: c.deadlineTime ?? '',
			reminders: [
				...(c.at ?? []).map(time => ({ kind: 'at' as const, time: parseIsoDateTime(time)! })),
				...(c.before ?? []).map(minutes => ({ kind: 'before' as const, minutes }))
			]
		});
		expect(core.reminders.times(t, c.lead ?? null).map(isoDateTime)).toEqual(c.expected);
		if (c.now) expect(core.reminders.deadlinePassed(t, parseIsoDateTime(c.now)!)).toBe(c.passed);
	});

	it('moves only the relative reminder when completing a repeat and keeps the fixed deadline', () => {
		activeCore.use(core);
		const now = parseIsoDateTime('2026-12-17T08:30')!;
		const p = core.parse('Call tomorrow morning every friday by tomorrow at 7pm ;1h ;today 6pm', [], now);
		const t = task('call', p.toTask(space));
		expect(core.reminders.times(t, 60).map(isoDateTime)).toEqual(['2026-12-17T18:00', '2026-12-18T09:00']);
		const [next] = completeOccurrence([t], t.id, t.day!);
		expect(core.reminders.times(next, 60).map(isoDateTime)).toEqual(['2026-12-25T09:00']);
		expect(next.deadline).toBe(dateOf(2026, 12, 18));
		expect(next.deadlineTime).toBe('7:00 PM');
		expect(core.reminders.deadlinePassed(next, parseIsoDateTime('2026-12-18T19:01')!)).toBe(true);
		expect(activeCore.current).toBe(core);
	});

	it('keeps task identity across 10,000 rows, with leads, duplicates and reassigned tasks', () => {
		activeCore.use(core);
		const day = dateOf(2026, 12, 18);
		const tasks = Array.from({ length: 10_000 }, (_, i) => task('id-' + i, {
			day, time: '10:00 AM', done: i % 4 === 0, who: i % 4 === 1 ? 'Luca' : i % 4 === 2 ? 'me' : '',
			reminders: [{ kind: 'before', minutes: 60 }, { kind: 'at', time: day * 1440 + 540 }]
		}));
		const at = dateOfMoment(day * 1440 + 540).getTime();
		const expected = tasks.filter(t => !t.done && t.who !== 'Luca').map(t => t.id);
		expect(alarms(tasks, 60, core.reminders).map(a => a.taskId)).toEqual(expected);
		const dueIn = reminderWindow(tasks);
		expect(dueIn(core.reminders, 60, at - 1, at).map(t => t.id)).toEqual(expected);
		expect(dueIn(core.reminders, 60, at, at + 1000)).toEqual([]);
		expect(activeCore.current).toBe(core);
	}, 30_000);

	it('keeps 10 AM local when the time zone changes without reloading the tasks', () => {
		const dueIn = reminderWindow([task('call', { day: dateOf(2026, 12, 19), time: '10:00 AM' })]);
		const at = (utcHour: number) => {
			const now = Date.UTC(2026, 11, 19, utcHour);
			return dueIn(core.reminders, 0, now - 20_000, now).map(t => t.id);
		};
		try {
			vi.stubEnv('TZ', 'Europe/Rome');
			expect(at(8)).toEqual([]);
			vi.stubEnv('TZ', 'America/New_York');
			expect(at(9)).toEqual([]);
			expect(at(15)).toEqual(['call']);
		} finally {
			vi.unstubAllEnvs();
		}
	});
});

it('discards an incomplete schedule and retries only the calculation', async () => {
	const at = parseIsoDateTime('2026-12-19T13:00')!;
	const now = dateOfMoment(at).getTime();
	const tasks = ['First', 'Second'].map(id => task(id, { reminders: [{ kind: 'at', time: at }] }));
	const times = vi.fn(kotlinCore.reminders.times).mockReturnValueOnce([]).mockImplementationOnce(() => { throw Error('test'); });
	activeCore.use({ ...kotlinCore, reminders: { ...kotlinCore.reminders, times } });
	const dueIn = reminderWindow(tasks);
	expect(withTaskCore(core => dueIn(core.reminders, null, now - 1, now))).toEqual(tasks);
	await Promise.resolve();
	expect(activeCore.current).toBe(webCore);
	expect(activeCore.failed).toBe('Kotlin/JS');
});

it('reuses unchanged local minutes and recalculates on a change of lead or engine', () => {
	const t = task('t', { day: dateOf(2026, 12, 19), time: '10:00 AM' });
	const dueIn = reminderWindow([t]);
	const at = dateOfMoment(t.day! * 1440 + 600).getTime();
	const core = { ...kotlinCore.reminders, times: vi.fn(kotlinCore.reminders.times) };
	expect(dueIn(core, 0, at - 100, at - 1)).toEqual([]);
	expect(dueIn(core, 0, at - 1, at)).toEqual([t]);
	expect(core.times).toHaveBeenCalledTimes(1);
	expect(dueIn(core, 10, at - 1, at)).toEqual([]);
	expect(core.times).toHaveBeenCalledTimes(2);
	expect(dueIn(webCore.reminders, 10, at - 600001, at - 600000)).toEqual([t]);
	expect(dueIn(core, 10, at - 1, at)).toEqual([]);
	expect(core.times).toHaveBeenCalledTimes(3);
});
