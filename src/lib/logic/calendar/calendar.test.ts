import { describe, expect, it } from 'vitest';
import type { SpaceId, TaskId } from '$lib/data/ids';
import { NO_HABIT, type Task } from '$lib/data/tasks/Task';
import { recurrence } from '$lib/logic/tasks/recurrence';
import { dateOf, timeOfDay, type LocalDate } from '$lib/logic/time';
import { calendarEntries, layoutDay, type CalendarEntry } from './calendar';

const day = (d: number, m = 12) => dateOf(2026, m, d);
let n = 0;
function task(title: string, on: LocalDate | null, more: Partial<Task> = {}): Task {
	return {
		id: `t${++n}` as TaskId,
		space: 's0' as SpaceId,
		title,
		desc: '',
		day: on,
		time: '',
		deadline: null,
		deadlineTime: '',
		prio: 4,
		durationMinutes: null,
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

/** Each day of [byDay] as "day: kind title, …", to compare at a glance. */
const lines = (byDay: Map<LocalDate, CalendarEntry[]>) =>
	[...byDay.entries()].sort(([a], [b]) => a - b).map(([d, es]) => `${d - day(0)}: ${es.map((e) => `${e.kind} ${e.task.title}`).join(', ')}`);

describe('calendarEntries', () => {
	it('puts a task on its day, the whole day first, then by time', () => {
		const tasks = [task('Lunch', day(2), { time: '1:00 PM', durationMinutes: 60 }), task('Call', day(2), { time: '9:30 AM' }), task('Water', day(2)), task('Inbox', null)];
		const byDay = calendarEntries(tasks, day(1), day(7));
		expect(lines(byDay)).toEqual(['2: task Water, task Call, task Lunch']);
		const call = byDay.get(day(2))![1];
		expect(call.time).toBe(timeOfDay(9, 30));
		expect(byDay.get(day(2))![2].minutes).toBe(60);
	});

	it('leaves out the days outside the range', () => {
		expect(lines(calendarEntries([task('Before', day(30, 11)), task('After', day(8))], day(1), day(7)))).toEqual([]);
	});

	it('shows the days a task repeats on after its own, not those before', () => {
		const weekly = task('Gym', day(2), { recurrence: recurrence('Week') });
		expect(lines(calendarEntries([weekly], day(1), day(31)))).toEqual(['2: task Gym', '9: repeat Gym', '16: repeat Gym', '23: repeat Gym', '30: repeat Gym']);
		// a task left undone long ago walks up to the days shown
		const daily = task('Stretch', day(1, 1), { recurrence: recurrence('Day') });
		expect(lines(calendarEntries([daily], day(5), day(7)))).toEqual(['5: repeat Stretch', '6: repeat Stretch', '7: repeat Stretch']);
	});

	it('keeps the 31st after a shorter month, and has no days ahead for a rule from completion', () => {
		const rent = task('Rent', dateOf(2026, 10, 31), { recurrence: recurrence('Month') });
		const days = [...calendarEntries([rent], dateOf(2026, 10, 1), day(31)).keys()].map((d) => d - dateOf(2026, 10, 1));
		// 31 Oct, 30 Nov, 31 Dec
		expect(days).toEqual([30, 60, 91]);
		const plants = task('Plants', day(2), { recurrence: recurrence('Week', 1, true) });
		expect(lines(calendarEntries([plants], day(1), day(31)))).toEqual(['2: task Plants']);
	});

	it('marks the day a task is due by, on its own day too', () => {
		const report = task('Report', day(2), { deadline: day(4), deadlineTime: '5:00 PM' });
		const essay = task('Essay', day(3), { deadline: day(3) });
		const byDay = calendarEntries([report, essay], day(1), day(7));
		expect(lines(byDay)).toEqual(['2: task Report', '3: task Essay', '4: deadline Report']);
		expect(byDay.get(day(3))![0].due).toBe(true);
		expect(byDay.get(day(4))![0].time).toBe(timeOfDay(17));
	});
});

describe('layoutDay', () => {
	const at = (title: string, h: number, m: number, minutes: number | null): CalendarEntry => ({
		kind: 'task',
		task: task(title, day(2)),
		day: day(2),
		time: timeOfDay(h, m),
		minutes,
		due: false,
		key: title
	});
	const cols = (es: CalendarEntry[]) => layoutDay(es).map((p) => `${p.entry.key} ${p.col}/${p.cols}`);

	it('gives a task the whole width when nothing meets it, and at least half an hour', () => {
		const [p] = layoutDay([at('Call', 9, 0, 10)]);
		expect([p.start, p.end, p.col, p.cols]).toEqual([540, 570, 0, 1]);
		expect(cols([at('A', 9, 0, 60), at('B', 10, 0, 60)])).toEqual(['A 0/1', 'B 0/1']);
	});

	it('puts those that meet side by side, each in the first column free', () => {
		expect(cols([at('A', 9, 0, 120), at('B', 9, 30, 30), at('C', 10, 0, 30), at('D', 12, 0, 30)])).toEqual(['A 0/2', 'B 1/2', 'C 1/2', 'D 0/1']);
		expect(cols([at('A', 9, 0, 60), at('B', 9, 0, 60), at('C', 9, 15, 30)])).toEqual(['A 0/3', 'B 1/3', 'C 2/3']);
	});

	it('leaves the whole day out, and stops at midnight', () => {
		const allDay: CalendarEntry = { ...at('All', 0, 0, null), time: null };
		const late = layoutDay([allDay, at('Late', 23, 30, 120)]);
		expect(late.map((p) => [p.entry.key, p.end])).toEqual([['Late', 1440]]);
	});
});
