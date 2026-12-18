import { afterEach, describe, expect, it, vi } from 'vitest';
import contract from '../../../../core/contracts/recurrence.json';
import type { SpaceId, TaskId } from '$lib/data/ids';
import { emptyTask, NO_HABIT, type Task, type RepeatUnit } from '$lib/data/tasks/Task';
import { activeCore } from '../add/activeCore.svelte';
import { kotlinCore } from '../add/kotlinCore';
import { webCore } from '../add/TaskCore';
import { calendarEntries } from '../calendar/calendar';
import { dateOf, isoDate, parseIsoDate, parseIsoDateTime } from '../time';
import { recurrence } from './recurrence';
import { completeOccurrence } from './completion';
import { descendantsOf } from './tasks';

const cores = [webCore, kotlinCore];
const space = 'test' as SpaceId;
const day = dateOf(2027, 1, 31);
const task = (id: string, extra: Partial<Task>): Task =>
	({ ...emptyTask(space), id: id as TaskId, title: id, day, ...extra });

afterEach(() => activeCore.use(webCore));

describe.each(cores)('$name recurring tasks', core => {
	it.each(contract.cases)('$name', c => {
		const r = recurrence(c.unit as RepeatUnit, c.interval, c.fromCompletion, c.anchorDay);
		const scheduled = parseIsoDate(c.scheduled)!;
		const today = parseIsoDate(c.today)!;
		const h = c.previous ? {
			...c.previous, lastCompleted: parseIsoDate(c.previous.lastCompleted), lastScheduled: parseIsoDate(c.previous.lastScheduled)
		} : NO_HABIT;
		const plan = core.recurrence.complete(r, scheduled, today, h);
		expect(isoDate(core.recurrence.next(r, scheduled, today))).toBe(c.next);
		expect(isoDate(plan.day)).toBe(c.next);
		expect(plan.anchorDay).toBe(c.anchorDay ?? Number(c.scheduled.slice(-2)));
		expect(plan.habit).toEqual({ ...(c.expected ?? { total: 1, streak: 1, best: 1 }), lastScheduled: scheduled, lastCompleted: today });
	});

	it('preserves the explicit start, deadline and relative reminder when a weekday conflicts', () => {
		activeCore.use(core);
		for (const start of [17, 18, 19]) {
			const now = parseIsoDateTime('2026-12-' + start + 'T09:00')!;
			const p = core.parse('Call tomorrow morning every friday by tomorrow at 7pm ;1h', [], now);
			const t = task('call', p.toTask(space));
			const first = dateOf(2026, 12, start + 1);
			expect(t.day).toBe(first);
			expect(completeOccurrence([t], t.id, first)).toEqual([{
				...t, day: first + 7, time: '10:00 AM', deadline: first, deadlineTime: '7:00 PM',
				reminders: [{ kind: 'before', minutes: 60 }], recurrence: recurrence('Week', 1, false, start + 1),
				habit: { total: 1, streak: 1, best: 1, lastCompleted: first, lastScheduled: first }
			}]);
		}
	});

	it('hides an overdue streak without changing the saved record', () => {
		const t = task('read', { habit: { ...NO_HABIT, streak: 7, total: 8, best: 7 } });
		expect(core.recurrence.currentStreak(t, day)).toBe(7);
		expect(core.recurrence.currentStreak(t, day + 1)).toBe(0);
		expect(core.recurrence.currentStreak({ ...t, done: true }, day + 1)).toBe(7);
		expect(t.habit.best).toBe(7);
	});

	it('projects a 42-day calendar for a daily task left open over a century ago', () => {
		activeCore.use(core);
		const t = task('century', { day: dateOf(1900, 1, 1), recurrence: recurrence('Day') });
		const entries = calendarEntries([t], day, day + 41);
		expect([...entries.keys()]).toEqual(Array.from({ length: 42 }, (_, i) => day + i));
		expect(entries.get(day)?.[0].kind).toBe('repeat');
	});

	it('completes 10,000 rows once without changing the source, including independent children', () => {
		activeCore.use(core);
		const parent = task('root', { recurrence: recurrence('Month') });
		const tasks = [parent, ...Array.from({ length: 9999 }, (_, i) =>
			task('task-' + i, { parentId: parent.id, recurrence: i % 2 ? null : recurrence('Day') }))];
		expect(descendantsOf(tasks, parent.id)).toHaveLength(9999);
		const changed = completeOccurrence(tasks, parent.id, day, true);
		expect(new Set(changed.map(t => t.id)).size).toBe(10_000);
		expect(changed.filter(t => t.habit.total === 1 && t.day === day + 1)).toHaveLength(5000);
		expect(changed.filter(t => t.day === day + 28)).toHaveLength(5000);
		expect(changed.every(t => !t.done && !t.started)).toBe(true);
		expect(tasks.every(t => t.habit.total === 0 && t.day === day)).toBe(true);
		expect(activeCore.current).toBe(core);
	});
});

it('visits each task once even with a cycle in an old import', () => {
	const a = task('a', { parentId: 'b' as TaskId, recurrence: recurrence('Day') });
	const b = task('b', { parentId: a.id, recurrence: recurrence('Week') });
	const c = task('c', { parentId: a.id });
	const tasks = [a, b, c];
	expect(descendantsOf(tasks, a.id)).toEqual([b, c]);
	const changed = completeOccurrence(tasks, a.id, day, true);
	expect(changed).toHaveLength(3);
	expect(changed.find(t => t.id === a.id)?.day).toBe(day + 1);
	expect(changed.find(t => t.id === b.id)?.day).toBe(day + 7);
	expect(changed.find(t => t.id === c.id)?.day).toBe(day + 1);
});

it('discards a partial calculation if a core fails midway through a tree', async () => {
	const parent = task('parent', { recurrence: recurrence('Week') });
	const child = task('child', { parentId: parent.id, recurrence: recurrence('Day') });
	const complete = vi.fn(kotlinCore.recurrence.complete)
		.mockImplementationOnce((r, s, t, h) => ({ ...kotlinCore.recurrence.complete(r, s, t, h), day: 0 }))
		.mockImplementationOnce(() => { throw new Error('injected failure'); });
	activeCore.use({ ...kotlinCore, recurrence: { ...kotlinCore.recurrence, complete } });
	const changed = completeOccurrence([parent, child], parent.id, day, true);
	expect(changed.map(t => [t.id, t.day, t.habit.total])).toEqual([['child', day + 1, 1], ['parent', day + 7, 1]]);
	expect(complete).toHaveBeenCalledTimes(2);
	await Promise.resolve();
	expect(activeCore.current).toBe(webCore);
	expect(activeCore.failed).toBe('Kotlin/JS');
});

it('walks an entire 400-year Gregorian cycle, checking month ends and every weekday', () => {
	const start = dateOf(1800, 1, 1);
	const monthly = recurrence('Month', 1, false, 31);
	const weekdays = recurrence('Weekday');
	for (let d = start; d < start + 146_097; d++) {
		const date = new Date(d * 86_400_000);
		const expected = Date.UTC(date.getUTCFullYear(), date.getUTCMonth() + 2, 0) / 86_400_000;
		const workday = d + ([1, 1, 1, 1, 1, 3, 2][date.getUTCDay()]);
		for (const core of cores) {
			const { next } = core.recurrence;
			if (next(monthly, d, d) !== expected || next(weekdays, d, d) !== workday)
				throw new Error(core.name + ' diverged on ' + isoDate(d));
		}
	}
}, 30_000);
