import { describe, expect, it } from 'vitest';
import type { ProjectId, SpaceId, TaskId } from '$lib/data/ids';
import type { Project } from '$lib/data/projects/Project';
import type { Space } from '$lib/data/spaces/Space';
import { emptyTask, ME, type Task } from '$lib/data/tasks/Task';
import { recurrence } from '$lib/logic/tasks/recurrence';
import { atTime, dateOf } from '$lib/logic/time';
import { canMove, movedTo, taskBoard, type BoardGroup, type BoardInputs } from './taskBoard';

const today = dateOf(2026, 11, 4);
/** 10:00 in the morning. */
const now = atTime(today, 600);
const home: Space = { id: 'home' as SpaceId, name: 'Home', palette: 0, prompt: '', people: [{ name: 'Luca', role: '' }] };
const work: Space = { id: 'work' as SpaceId, name: 'Work', palette: 1, prompt: '', people: [{ name: 'Anna', role: '' }] };
const projects: Project[] = [
	{ id: 'garden' as ProjectId, space: home.id, name: 'Garden', icon: '' },
	{ id: 'launch' as ProjectId, space: work.id, name: 'Launch', icon: '' }
];
let n = 0;
const task = (extra: Partial<Task>): Task => ({ ...emptyTask(home.id), id: `t${++n}` as TaskId, title: `Task ${n}`, ...extra });

const boardOf = (group: BoardGroup, visible: Task[], extra: Partial<BoardInputs> = {}) =>
	taskBoard({ group, visible, all: visible, spaces: [home, work], projects, space: null, projectPicked: false, today, now, ...extra });
const titles = (group: BoardGroup, visible: Task[], extra: Partial<BoardInputs> = {}) =>
	Object.fromEntries(boardOf(group, visible, extra).map((c) => [c.label, c.tasks.map((t) => t.title)]));
const column = (group: BoardGroup, label: string, extra: Partial<BoardInputs> = {}) => boardOf(group, [], extra).find((c) => c.label === label)!;

describe('taskBoard', () => {
	it('by status: to do, in progress (started, or its time has come), completed', () => {
		const tasks = [
			task({ title: 'Plan' }),
			task({ title: 'Started', started: true }),
			task({ title: 'At nine', day: today, time: '9:00 AM' }),
			task({ title: 'At noon', day: today, time: '12:00 PM' }),
			task({ title: 'Done', done: true })
		];
		expect(titles('status', tasks)).toEqual({
			'To do': ['At noon', 'Plan'],
			'In progress': ['At nine', 'Started'],
			Completed: ['Done']
		});
	});

	it('by date: overdue and earlier only when something is there; no date first', () => {
		const tasks = [
			task({ title: 'Someday' }),
			task({ title: 'Today', day: today }),
			task({ title: 'Friday', day: today + 2 }),
			task({ title: 'Next month', day: today + 30 })
		];
		expect(Object.keys(titles('day', tasks))).toEqual(['No date', 'Today', 'Tomorrow', 'Next 7 days', 'Later']);
		const late = [...tasks, task({ title: 'Late', day: today - 1 }), task({ title: 'Was done', day: today - 3, done: true })];
		expect(titles('day', late)).toMatchObject({ Earlier: ['Was done'], Overdue: ['Late'], 'Next 7 days': ['Friday'] });
	});

	it('by priority, each column by day and time, those without a date last', () => {
		const tasks = [
			task({ title: 'Free', prio: 1 }),
			task({ title: 'Evening', prio: 1, day: today, time: '7:00 PM' }),
			task({ title: 'Morning', prio: 1, day: today, time: '8:00 AM' }),
			task({ title: 'Plain' })
		];
		expect(titles('priority', tasks)).toEqual({ Urgent: ['Morning', 'Evening', 'Free'], High: [], Medium: [], 'No priority': ['Plain'] });
	});

	it("by project: every project of the spaces shown, with its space's name in all of them", () => {
		const tasks = [task({ title: 'Mow', projectId: 'garden' as ProjectId }), task({ title: 'Loose' }), task({ title: 'Gone', projectId: 'deleted' as ProjectId })];
		const all = boardOf('project', tasks);
		expect(all.map((c) => [c.label, c.sub])).toEqual([
			['No project', ''],
			['Garden', 'Home'],
			['Launch', 'Work']
		]);
		expect(titles('project', tasks)).toMatchObject({ 'No project': ['Loose', 'Gone'], Garden: ['Mow'] });
		expect(boardOf('project', tasks, { space: home.id }).map((c) => c.label)).toEqual(['No project', 'Garden']);
	});

	it('by person: you, the people of the spaces, somebody no longer among them, nobody', () => {
		const tasks = [task({ title: 'Mine', who: ME }), task({ title: 'Old', who: 'Marco' }), task({ title: 'Free', who: '' })];
		expect(titles('who', tasks)).toEqual({ You: ['Mine'], Luca: [], Anna: [], Marco: ['Old'], Nobody: ['Free'] });
	});

	it("a subtask is a card of its own, with its parent's title; a parent counts its subtasks", () => {
		const parent = task({ title: 'Move house' });
		const child = task({ title: 'Boxes', parentId: parent.id, started: true });
		const board = boardOf('status', [parent, child]);
		expect(board[0].card(board[0].tasks[0])).toMatchObject({ parentTitle: null, progress: [0, 1] });
		expect(board[1].card(board[1].tasks[0])).toMatchObject({ parentTitle: 'Move house', progress: null, inProgress: true });
	});
});

describe('moving a card', () => {
	it('to a status: started, back to do, or completed by its own rule', () => {
		const t = task({ done: true });
		expect(movedTo('status', column('status', 'In progress'), t, today)).toMatchObject({ done: false, started: true });
		expect(movedTo('status', column('status', 'To do'), task({ started: true }), today)).toMatchObject({ done: false, started: false });
		expect(movedTo('status', column('status', 'Completed'), task({}), today)).toBe('complete');
		expect(canMove('status', column('status', 'Completed'), t, [home], today, now)).toBe(false);
	});

	it("a task whose time has come can't be to do again: it would be in progress all the same", () => {
		const nine = task({ day: today, time: '9:00 AM', started: true });
		expect(canMove('status', column('status', 'To do'), nine, [home], today, now)).toBe(false);
		expect(canMove('status', column('status', 'To do'), task({ day: today, time: '6:00 PM', started: true }), [home], today, now)).toBe(true);
	});

	it('to a day: today, tomorrow, a week from now, or no date; not among the overdue, nor a habit off its date', () => {
		const t = task({ day: today - 2, started: true });
		const later = { ...column('day', 'Later'), open: true };
		expect(movedTo('day', column('day', 'Tomorrow'), t, today)).toMatchObject({ day: today + 1, started: false });
		expect(movedTo('day', later, t, today)).toMatchObject({ day: today + 7 });
		expect(canMove('day', column('day', 'Next 7 days'), t, [home], today, now)).toBe(false);
		const habit = task({ day: today, recurrence: recurrence('Day', 1, false, null) });
		expect(canMove('day', column('day', 'No date'), habit, [home], today, now)).toBe(false);
		expect(canMove('day', column('day', 'No date'), t, [home], today, now)).toBe(true);
	});

	it('to a project or a person of its own space only', () => {
		const t = task({});
		const spaces = [home, work];
		expect(canMove('project', column('project', 'Garden'), t, spaces, today, now)).toBe(true);
		expect(canMove('project', column('project', 'Launch'), t, spaces, today, now)).toBe(false);
		expect(canMove('project', column('project', 'No project'), t, spaces, today, now)).toBe(false);
		expect(movedTo('project', column('project', 'Garden'), t, today)).toMatchObject({ projectId: 'garden' });
		expect(canMove('who', column('who', 'Luca'), t, spaces, today, now)).toBe(true);
		expect(canMove('who', column('who', 'Anna'), t, spaces, today, now)).toBe(false);
		expect(canMove('who', column('who', 'You'), t, spaces, today, now)).toBe(true);
		expect(movedTo('who', column('who', 'Nobody'), task({ who: ME }), today)).toMatchObject({ who: '' });
	});

	it('to another space: without its project, its parent and its note, as the editor moves it', () => {
		const t = task({ projectId: 'garden' as ProjectId, parentId: 'p' as TaskId, prio: 2 });
		expect(movedTo('space', column('space', 'Work'), t, today)).toMatchObject({ space: work.id, projectId: null, parentId: null, noteId: null, prio: 2 });
	});
});
