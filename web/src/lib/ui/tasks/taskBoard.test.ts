import { describe, expect, it } from 'vitest';
import type { ProjectId, SpaceId, TaskId } from '$lib/data/ids';
import type { Project } from '$lib/data/projects/Project';
import type { Space } from '$lib/data/spaces/Space';
import { emptyTask, ME, type Task } from '$lib/data/tasks/Task';
import { EVERYWHERE, Pool, type PoolPlace } from '$lib/logic/pool/Pool';
import { recurrence } from '$lib/logic/tasks/recurrence';
import { atTime, dateOf } from '$lib/logic/time';
import { onBoard, taskBoard, type BoardGroup } from './taskBoard';

/** A Wednesday, at 10:00. */
const today = dateOf(2026, 11, 4);
const now = atTime(today, 600);
const home: Space = { id: 'home' as SpaceId, name: 'Home', palette: 0, prompt: '', people: [{ name: 'Luca', role: '' }] };
const work: Space = { id: 'work' as SpaceId, name: 'Work', palette: 1, prompt: '', people: [{ name: 'Anna Rossi', role: '' }] };
const projects: Project[] = [
	{ id: 'garden' as ProjectId, space: home.id, name: 'Garden', icon: '' },
	{ id: 'launch' as ProjectId, space: work.id, name: 'Launch', icon: '' },
	{ id: 'garden2' as ProjectId, space: work.id, name: 'garden', icon: '' }
];
let n = 0;
const task = (extra: Partial<Task>): Task => ({ ...emptyTask(home.id), id: `t${++n}` as TaskId, title: `Task ${n}`, ...extra });

const boardOf = (group: BoardGroup, tasks: Task[] = [], place: PoolPlace = EVERYWHERE) => taskBoard({ group, pool: new Pool([home, work], projects, tasks), place, today, now });
const titles = (group: BoardGroup, tasks: Task[]) => Object.fromEntries(boardOf(group, tasks).map((c) => [c.label, c.tasks.map((t) => t.title)]));
const column = (group: BoardGroup, label: string, tasks: Task[] = []) => boardOf(group, tasks).find((c) => c.label === label)!;

describe('the columns', () => {
	it('by status: to do, in progress (started, or its time has come), done', () => {
		const tasks = [
			task({ title: 'Plan' }),
			task({ title: 'Started', started: true }),
			task({ title: 'At nine', day: today, time: '9:00 AM' }),
			task({ title: 'At noon', day: today, time: '12:00 PM' }),
			task({ title: 'Over', done: true })
		];
		expect(titles('status', tasks)).toEqual({ 'To do': ['At noon', 'Plan'], 'In progress': ['At nine', 'Started'], Done: ['Over'] });
	});

	it('by day: overdue and this week only when something is there', () => {
		const tasks = [
			task({ title: 'Someday' }),
			task({ title: 'Now', day: today }),
			task({ title: 'Monday', day: today + 5 }),
			task({ title: 'Next month', day: today + 30 }),
			task({ title: 'Over', day: today, done: true })
		];
		expect(titles('day', tasks)).toEqual({ Today: ['Now'], Tomorrow: [], 'Next week': ['Monday'], Later: ['Next month'], 'No date': ['Someday'] });
		const more = [...tasks, task({ title: 'Late', day: today - 1 }), task({ title: 'Friday', day: today + 2 })];
		expect(Object.keys(titles('day', more))).toEqual(['Overdue', 'Today', 'Tomorrow', 'This week', 'Next week', 'Later', 'No date']);
		expect(titles('day', more)).toMatchObject({ Overdue: ['Late'], 'This week': ['Friday'] });
	});

	it('by priority, each column by day and time, those without a date last', () => {
		const tasks = [
			task({ title: 'Free', prio: 1 }),
			task({ title: 'Evening', prio: 1, day: today, time: '7:00 PM' }),
			task({ title: 'Morning', prio: 1, day: today, time: '8:00 AM' }),
			task({ title: 'Plain' })
		];
		expect(titles('priority', tasks)).toEqual({ '!!! Urgent': ['Morning', 'Evening', 'Free'], '!! High': [], '! Medium': [], 'No priority': ['Plain'] });
	});

	it('by project: those of the place, of one name one column', () => {
		const tasks = [
			task({ title: 'Mow', projectId: 'garden' as ProjectId }),
			task({ title: 'Plant', space: work.id, projectId: 'garden2' as ProjectId }),
			task({ title: 'Loose' }),
			task({ title: 'Gone', projectId: 'deleted' as ProjectId })
		];
		expect(titles('project', tasks)).toEqual({ 'No project': ['Loose', 'Gone'], '#Garden': ['Mow', 'Plant'], '#Launch': [] });
		expect(boardOf('project', tasks, { space: home.id, tag: null }).map((c) => c.label)).toEqual(['No project', '#Garden']);
	});

	it('by person: you, the people of the spaces, and who is no longer among them', () => {
		const tasks = [task({ title: 'Mine', who: ME }), task({ title: 'Old', who: 'Marco' })];
		expect(titles('person', tasks)).toEqual({ You: ['Mine'], Luca: [], 'Anna Rossi': [], Marco: ['Old'] });
	});

	it('a subtask is with its task, unless it has a day of its own', () => {
		const parent = task({ title: 'Move house' });
		const boxes = task({ title: 'Boxes', parentId: parent.id });
		const van = task({ title: 'Van', parentId: parent.id, day: today });
		const board = boardOf('status', [parent, boxes, van]);
		expect(board[0].tasks.map((t) => t.title)).toEqual(['Van', 'Move house']);
		expect(onBoard(board, boxes.id)).toBe(false);
		expect(onBoard(board, van.id)).toBe(true);
	});

	it('says what a task written for each starts from', () => {
		const written = (group: BoardGroup, tasks: Task[] = []) => boardOf(group, tasks).map((c) => c.write);
		expect(written('status')).toEqual(['', null, null]);
		expect(written('priority')).toEqual(['!!!', '!!', '!', '']);
		expect(written('project')).toEqual(['', '#Garden', '#Launch']);
		expect(written('person', [task({ who: 'Marco' })])).toEqual(['', '@Luca', '@Anna', null]);
		expect(written('day', [task({ day: today - 1 })])).toEqual([null, 'today', 'tomorrow', expect.any(String), expect.any(String), '']);
	});
});

describe('a card put in another column', () => {
	it('of status: started, to do again, or completed by its own rule', () => {
		const done = task({ done: true });
		expect(column('status', 'In progress').put(done)).toMatchObject({ done: false, started: true });
		expect(column('status', 'To do').put(task({ started: true }))).toMatchObject({ done: false, started: false });
		expect(column('status', 'Done').put(task({}))).toBe('complete');
		expect(column('status', 'Done').put(done)).toBeNull();
	});

	it("a task whose time has come can't be to do again: it would be in progress all the same", () => {
		expect(column('status', 'To do').put(task({ day: today, time: '9:00 AM', started: true }))).toBeNull();
		expect(column('status', 'To do').put(task({ day: today, time: '6:00 PM', started: true }))).toMatchObject({ started: false });
	});

	it('of day: to it, or off it; not in the past, on one of several days, nor a habit off its date', () => {
		const t = task({ day: today - 2, started: true });
		const friday = task({ day: today + 2 });
		expect(column('day', 'Tomorrow').put(t)).toMatchObject({ day: today + 1, started: false });
		// the Monday after
		expect(column('day', 'Next week').put(t)).toMatchObject({ day: today + 5 });
		expect(column('day', 'Later').put(t)).toMatchObject({ day: today + 12 });
		expect(column('day', 'This week', [friday]).put(t)).toBeNull();
		expect(column('day', 'Overdue', [t]).put(friday)).toBeNull();
		expect(column('day', 'No date').put(t)).toMatchObject({ day: null });
		expect(column('day', 'No date').put(task({ day: today, recurrence: recurrence('Day', 1, false, null) }))).toBeNull();
	});

	it('of a project or a person: only one of its own space', () => {
		const t = task({});
		expect(column('project', '#Garden').put(t)).toMatchObject({ projectId: 'garden' });
		expect(column('project', '#Garden').put(task({ space: work.id }))).toMatchObject({ projectId: 'garden2' });
		expect(column('project', '#Launch').put(t)).toBeNull();
		expect(column('project', 'No project').put(t)).toBeNull();
		expect(column('project', 'No project').put(task({ projectId: 'garden' as ProjectId }))).toMatchObject({ projectId: null });
		expect(column('person', 'Luca').put(t)).toMatchObject({ who: 'Luca' });
		expect(column('person', 'Anna Rossi').put(t)).toBeNull();
		expect(column('person', 'You').put(task({ who: 'Luca' }))).toMatchObject({ who: ME });
	});
});
