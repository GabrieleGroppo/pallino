import { describe, expect, it } from 'vitest';
import type { SpaceId, TaskId } from '$lib/data/ids';
import { ME, emptyTask, type Task } from '$lib/data/tasks/Task';
import { atTime, dateOf, timeOfDay } from '$lib/logic/time';
import { isYours } from './people';
import { kotlinCore } from '../core/kotlinCore';
import { alarms } from './reminders';

/* Cases from ReminderTest.kt (onlyYoursAndNobodysGoOff). */

const today = dateOf(2026, 11, 4);
const task = (id: number, title: string, extra: Partial<Task>): Task => ({ ...emptyTask('s' as SpaceId), id: `t${id}` as TaskId, title, ...extra });

describe('alarms', () => {
	it('go off only for your tasks and nobody’s: someone else’s is theirs to be reminded of', () => {
		const tasks = [
			task(1, 'Mine', { day: today, time: '5:00 PM', who: ME }),
			task(2, 'Luca’s', { day: today, time: '5:00 PM', who: 'Luca', deadline: today + 1, reminders: [{ kind: 'at', time: atTime(today, timeOfDay(16)) }] }),
			task(3, 'Nobody’s', { day: today, time: '6:00 PM' }),
			task(4, 'Luca’s, left behind', { day: today - 1, who: 'Luca' }),
			task(5, 'Luca’s tomorrow', { day: today + 1, who: 'Luca' })
		];
		expect(alarms(tasks, 0, kotlinCore.reminders)).toEqual([
			{ taskId: 't1', at: atTime(today, timeOfDay(17)) },
			{ taskId: 't3', at: atTime(today, timeOfDay(18)) }
		]);
	});

	it('a task assigned to someone else says nothing, its own reminders neither', () => {
		const luca = task(1, 'Book the hall', { day: today, time: '5:00 PM', who: 'Luca', reminders: [{ kind: 'before', minutes: 30 }] });
		expect(alarms([luca], 10, kotlinCore.reminders)).toEqual([]);
		expect(alarms([{ ...luca, who: ME }], 10, kotlinCore.reminders).map((a) => a.at)).toEqual([atTime(today, timeOfDay(16, 30)), atTime(today, timeOfDay(16, 50))]);
	});

	it('nothing for a task that is done', () => {
		expect(alarms([task(1, 'Mine', { day: today, time: '5:00 PM', who: ME, done: true })], 0, kotlinCore.reminders)).toEqual([]);
	});
});

describe('isYours', () => {
	it('is yours, or nobody’s', () => {
		expect(isYours({ who: ME })).toBe(true);
		expect(isYours({ who: '' })).toBe(true);
		expect(isYours({ who: 'Luca' })).toBe(false);
	});
});
