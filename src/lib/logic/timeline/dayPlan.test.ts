import { describe, expect, it } from 'vitest';
import type { SpaceId, TaskId } from '$lib/data/ids';
import { NO_HABIT, type Task } from '$lib/data/tasks/Task';
import { atTime, dateOf, isoTime, mondayOf, timeOfDay, type LocalDate } from '$lib/logic/time';
import { hidesTask } from '$lib/logic/tasks/othersTasks';
import { openByDay, planDay, type DayPlan } from './dayPlan';

// the cases of DayPlanTest.kt
const today = dateOf(2026, 11, 25);
const at = (h: number, m = 0) => atTime(today, timeOfDay(h, m));
let n = 0;
function task(title: string, day: LocalDate | null = today, time = '', minutes: number | null = null, more: Partial<Task> = {}): Task {
	return {
		id: `t${++n}` as TaskId,
		space: 's0' as SpaceId,
		title,
		desc: '',
		day,
		time,
		deadline: null,
		deadlineTime: '',
		prio: 4,
		durationMinutes: minutes,
		tags: [],
		who: '',
		location: '',
		done: false,
		started: false,
		noteId: null,
		parentId: null,
		projectId: null,
		reminders: [],
		recurrence: null,
		habit: NO_HABIT,
		...more
	} as Task;
}

/** The timeline as one line per item, to compare at a glance. */
const lines = (plan: DayPlan) =>
	plan.timeline.map((i) =>
		i.kind === 'block'
			? `${isoTime(i.start)} ${i.task.title}${i.minutes == null ? '' : ` ${i.minutes}m`}${i.overlaps ? ' overlaps' : ''}${i.elsewhere ? ' elsewhere' : ''}`
			: i.kind === 'free'
				? `free ${isoTime(i.from)}-${isoTime(i.to)}`
				: `now ${isoTime(i.time)}`
	);

describe('the plan of a day', () => {
	it('goes from the top down with the free time and now', () => {
		const plan = planDay(
			[
				task('Lunch with Marta', today, '1:00 PM', 60),
				task('Thesis: chapter 3', today, '9:00 AM', 90),
				task('Call the bank', today, '11:00 AM'),
				task('Gym', today, '6:30 PM', 60)
			],
			today,
			at(11, 40)
		);
		expect(lines(plan)).toEqual([
			'09:00 Thesis: chapter 3 90m',
			'free 10:30-11:00',
			'11:00 Call the bank',
			'now 11:40',
			'free 11:40-13:00',
			'13:00 Lunch with Marta 60m',
			'free 14:00-18:30',
			'18:30 Gym 60m'
		]);
		expect(plan.plannedMinutes).toBe(210);
		expect(plan.open).toBe(4);
	});

	it('needs no line for now while a task goes on', () => {
		const tasks = [task('Thesis', today, '9:00 AM', 120), task('Lunch', today, '12:30 PM', 45)];
		expect(lines(planDay(tasks, today, at(10)))).toEqual(['09:00 Thesis 120m', 'free 11:00-12:30', '12:30 Lunch 45m']);
		// before everything, and once everything is over
		expect(lines(planDay(tasks, today, at(7, 15)))[0]).toBe('now 07:15');
		expect(lines(planDay(tasks, today, at(21))).at(-1)).toBe('now 21:00');
		// free time already gone isn't counted, and what's left under a quarter of an hour isn't either
		expect(lines(planDay(tasks, today, at(12, 20)))).toEqual(['09:00 Thesis 120m', 'now 12:20', '12:30 Lunch 45m']);
	});

	it('on another day has no now, and that day’s tasks alone', () => {
		const tomorrow = today + 1;
		const plan = planDay([task('Exam', tomorrow, '9:00 AM', 120), task('Left behind', today - 2), task('Buy milk', tomorrow)], tomorrow, at(10));
		expect(lines(plan)).toEqual(['09:00 Exam 120m']);
		// what is overdue belongs to today, not to every day
		expect(plan.anytime.map((t) => t.title)).toEqual(['Buy milk']);
	});

	it('marks a task that starts before the one above ends', () => {
		const tomorrow = today + 1;
		// the lecture ends at 12:00: the coffee overlaps it, and the free time is counted from the lecture's end
		expect(
			lines(
				planDay(
					[task('Lecture', tomorrow, '9:00 AM', 180), task('Coffee with Luca', tomorrow, '10:00 AM', 30), task('Reading', tomorrow, '12:30 PM', 30)],
					tomorrow,
					at(8)
				)
			)
		).toEqual(['09:00 Lecture 180m', '10:00 Coffee with Luca 30m overlaps', 'free 12:00-12:30', '12:30 Reading 30m']);
	});

	it('has today, at any time, what is left behind and what is due', () => {
		const plan = planDay(
			[
				task('Water the plants'),
				task('Pay the rent', today - 3),
				task('Hand in the form', null, '', null, { deadline: today, deadlineTime: '5:00 PM' }),
				task('Renew the card', null, '', null, { deadline: today - 1 }),
				task('Someday', null),
				task('Next week', null, '', null, { deadline: today + 7 }),
				task('Urgent email', today, '', null, { prio: 1 }),
				task('Done already', today, '', null, { done: true }),
				task('Done long ago', today - 2, '', null, { done: true }),
				// a time that isn't one stays at no particular time
				task('Odd time', today, 'soon')
			],
			today,
			at(9)
		);
		expect(plan.anytime.map((t) => t.title)).toEqual([
			'Pay the rent',
			'Renew the card',
			'Hand in the form',
			'Urgent email',
			'Water the plants',
			'Odd time',
			'Done already'
		]);
		expect(plan.timeline).toEqual([]);
		expect(plan.done).toBe(1);
	});

	it('keeps the order of the same time, and done tasks in their place', () => {
		const plan = planDay([task('Stand-up', today, '9:00 AM', 15, { done: true }), task('Review', today, '9:00 AM', 30)], today, at(9, 5));
		expect(lines(plan)).toEqual(['09:00 Stand-up 15m', '09:00 Review 30m overlaps']);
		expect(plan.blocks.at(-1)?.end).toBe(timeOfDay(9, 30));
		expect(planDay([], today, at(12)).isEmpty).toBe(true);
	});

	it('ends a task that goes on past midnight, and has no free time after it', () => {
		const plan = planDay([task('Party', today, '11:00 PM', 180)], today, at(8));
		expect(lines(plan)).toEqual(['now 08:00', 'free 08:00-23:00', '23:00 Party 180m']);
		expect(plan.blocks[0].end).toBe(timeOfDay(23) + 180);
	});
});

describe('A space or a project shown (0.27)', () => {
	it('keeps only the timed tasks of the others, standing out when they clash on either side', () => {
		const thesis = 'thesis' as Task['projectId'];
		const other = 'exams' as Task['projectId'];
		const tasks = [
			task('Early', today, '8:00 AM', 60),
			task('Lecture', today, '8:30 AM', 60, { projectId: other }),
			task('Write', today, '9:00 AM', 60, { projectId: thesis }),
			task('Call', today, '9:45 AM', 15, { projectId: other }),
			task('After', today, '10:00 AM', 30),
			task('Read', today, '', null, { projectId: thesis }),
			task('Revise', today, '', null, { projectId: other }),
			task('Earlier', today - 1, '8:00 AM'),
			task('Coincident', today, '2:00 PM'),
			task('Meet', today, '2:00 PM', null, { projectId: thesis })
		];
		const inThesis = (t: Task) => t.projectId === thesis;
		const plan = planDay(tasks, today, at(7), inThesis);
		expect(plan.anytime.map((t) => t.title)).toEqual(['Read']);
		expect(plan.blocks.filter((b) => b.elsewhere && b.overlaps).map((b) => b.task.title)).toEqual(['Lecture', 'Call', 'Coincident']);
		expect(plan.blocks.filter((b) => b.elsewhere && !b.overlaps).map((b) => b.task.title)).toEqual(['Early', 'After']);
		expect(plan.plannedMinutes).toBe(60);
		expect(plan.open).toBe(3);
		// the free time is the same, whatever is shown
		expect(planDay(tasks, today, at(7)).timeline.filter((i) => i.kind === 'free')).toEqual(plan.timeline.filter((i) => i.kind === 'free'));
	});

	it('counts the open days of what is shown only', () => {
		const other = 's1' as SpaceId;
		const tasks = [task('Mine', today + 1), task('Theirs', today + 2, '', null, { space: other })];
		const open = openByDay(tasks, at(7), (t) => t.space === ('s0' as SpaceId));
		expect([...open.entries()]).toEqual([[today + 1, 1]]);
	});
});

describe('What is shown', () => {
	it("leaves out someone else's tasks, unless shown in a space of one's own (OthersTasksTest)", () => {
		const mine = task('Mine', today, '', null, { who: 'me' });
		const nobodys = task('Nobody’s', today, '', null, { who: '' });
		const luca = task('Luca’s', today, '', null, { who: 'Luca' });
		const shared = task('Anna’s, shared', today, '', null, { who: 'Anna', space: 's1' as SpaceId });
		const memberOf = new Set(['s1' as SpaceId]);
		const shown = (showWhereOwner: boolean) => [mine, nobodys, luca, shared].filter((t) => !hidesTask({ memberOf, showWhereOwner }, t)).map((t) => t.title);
		expect(shown(false)).toEqual(['Mine', 'Nobody’s']);
		expect(shown(true)).toEqual(['Mine', 'Nobody’s', 'Luca’s']);
	});

	it('counts the open tasks of each day, today with what is late', () => {
		const tasks = [task('a'), task('b', today + 1), task('c', today + 1), task('late', today - 2), task('done', today + 1, '', null, { done: true })];
		const open = openByDay(tasks, at(9));
		expect(open.get(today)).toBe(2);
		expect(open.get(today + 1)).toBe(2);
		// late: counted on today, and still on its own day
		expect(open.get(today - 2)).toBe(1);
		expect(openByDay([], at(9)).size).toBe(0);
	});

	it('weeks start on Monday', () => {
		// Wednesday 25 November 2026
		expect(mondayOf(today)).toBe(dateOf(2026, 11, 23));
		expect(mondayOf(dateOf(2026, 11, 23))).toBe(dateOf(2026, 11, 23));
		expect(mondayOf(dateOf(2026, 11, 29))).toBe(dateOf(2026, 11, 23));
	});
});
