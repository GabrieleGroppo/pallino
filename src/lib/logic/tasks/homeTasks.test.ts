import { describe, expect, it } from 'vitest';
import type { SpaceId, TaskId } from '$lib/data/ids';
import { emptyTask, type Task } from '$lib/data/tasks/Task';
import { parseIsoDate } from '$lib/logic/time';
import { noteDateLabel } from '$lib/logic/dates';
import { firstDay, homeTasks } from './homeTasks';

const today = parseIsoDate('2026-11-04')!;
const task = (id: string, extra: Partial<Task>): Task => ({ ...emptyTask('s' as SpaceId), id: id as TaskId, title: id, ...extra });
const ids = (tasks: Task[]) => tasks.map((t) => t.id);

describe('homeTasks', () => {
	it('has each open task once: today first, then what is late, then the week', () => {
		const home = homeTasks(
			[
				task('late', { day: today - 2 }),
				task('late but due today', { day: today - 3, deadline: today }),
				task('today and due later', { day: today, deadline: today + 3 }),
				task('late, due this week', { day: today - 1, deadline: today + 2 }),
				task('in six days', { day: today + 6 }),
				task('in seven days', { day: today + 7 }),
				task('no date', {}),
				task('done', { day: today, done: true })
			],
			today
		);
		expect(ids(home.today)).toEqual(['late but due today', 'today and due later']);
		expect(ids(home.overdue)).toEqual(['late', 'late, due this week']);
		expect(ids(home.next)).toEqual(['in six days']);
	});

	it('goes by time in the day, by day before that', () => {
		const home = homeTasks(
			[
				task('urgent', { day: today, prio: 1 }),
				task('evening', { day: today, time: '9:00 PM', prio: 1 }),
				task('someday today', { day: today, prio: 4 }),
				task('morning', { day: today, time: '9:00 AM' }),
				task('friday', { day: today + 2 }),
				task('tomorrow', { day: today + 1 }),
				task('tomorrow at 8', { day: today + 1, time: '8:00 AM' })
			],
			today
		);
		expect(ids(home.today)).toEqual(['morning', 'evening', 'urgent', 'someday today']);
		expect(ids(home.next)).toEqual(['tomorrow at 8', 'tomorrow', 'friday']);
	});

	it('takes the first of the day and the deadline', () => {
		expect(firstDay(task('a', { day: today + 2, deadline: today }))).toBe(today);
		expect(firstDay(task('b', { deadline: today }))).toBe(today);
		expect(firstDay(task('c', {}))).toBeNull();
	});
});

describe('noteDateLabel', () => {
	it('is near days in words, others as a short date', () => {
		expect([0, 1, 2, 6, 7].map((n) => noteDateLabel(today - n, today))).toEqual(['Today', 'Yesterday', '2 days ago', '6 days ago', '28 Oct']);
		expect(noteDateLabel(parseIsoDate('2025-10-28')!, today)).toBe('28 Oct 2025');
	});
});
