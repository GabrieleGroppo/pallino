import { describe, expect, it } from 'vitest';
import type { SpaceId, TaskId } from '$lib/data/ids';
import { emptyTask, type Task } from '$lib/data/tasks/Task';
import { dateOf } from '$lib/logic/time';
import { recurrence } from './recurrence';
import { movedToTomorrow, plannedOn } from './tasks';

const today = dateOf(2026, 11, 4);
const task = (extra: Partial<Task>): Task => ({ ...emptyTask('s' as SpaceId), id: 't1' as TaskId, title: 'Book the hall', ...extra });

describe('plannedOn', () => {
	it('puts a task on the day chosen, not one after its own (what T does)', () => {
		const friday = task({ day: today + 9, time: '5:00 PM' });
		expect(plannedOn(friday, today + 1, today)).toMatchObject({ day: today + 1, time: '5:00 PM' });
		expect(movedToTomorrow(friday, today).day).toBe(today + 10);
	});

	it('takes a task off its date, keeping its time, as the editor does', () => {
		expect(plannedOn(task({ day: today, time: '9:00 AM' }), null, today)).toMatchObject({ day: null, time: '9:00 AM' });
	});

	it('a task put off is no longer in progress; one brought to today still is', () => {
		const started = task({ day: today - 2, started: true });
		expect(plannedOn(started, today + 1, today).started).toBe(false);
		expect(plannedOn(started, today, today).started).toBe(true);
	});

	it("a habit's rule takes the new day as its own", () => {
		const monthly = task({ day: dateOf(2026, 10, 31), recurrence: recurrence('Month', 1, false, 31) });
		expect(plannedOn(monthly, today + 7, today).recurrence).toEqual(recurrence('Month', 1, false, null));
	});
});
