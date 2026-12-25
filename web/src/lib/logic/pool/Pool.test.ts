import { describe, expect, it } from 'vitest';
import type { ProjectId, SpaceId, TaskId } from '$lib/data/ids';
import type { Project } from '$lib/data/projects/Project';
import type { Space } from '$lib/data/spaces/Space';
import { emptyTask, type Task } from '$lib/data/tasks/Task';
import { loadTaskCore } from '$lib/logic/core/sharedCore';
import { atTime, dateOf } from '$lib/logic/time';
import { EVERYWHERE, openIn, Pool, type PoolPlace } from './Pool';
import { PoolLine } from './PoolLine';
import { groupingsIn, poolSections, sectionsIn, statsIn, TASK_GROUPINGS, type PoolSection, type TaskGrouping } from './sections';

/* Port of logic/pool/PoolTest.kt. */

await loadTaskCore();

const today = dateOf(2026, 12, 23);
const uni = 'uni' as SpaceId;
const home = 'home' as SpaceId;
const club = 'club' as SpaceId;
const space = (name: string, palette: number, id: SpaceId, people: string[] = []): Space => ({ id, name, palette, prompt: '', people: people.map((n) => ({ name: n, role: '' })) });
const spaces = [space('Club', 2, club, ['Luca', 'Marta']), space('University', 0, uni), space('Personal', 1, home)];
const project = (id: string, of: SpaceId, name: string): Project => ({ id: id as ProjectId, space: of, name, icon: '' });
const thesis = project('p1', uni, 'Thesis');
const dinner = project('p2', club, 'Charity dinner');
const dinnerHome = project('p3', home, 'Charity dinner');
const exam = project('p4', uni, 'Exam');
const projects = [exam, thesis, dinner, dinnerHome];
let n = 0;
const task = (title: string, of: SpaceId = home, more: Partial<Task> = {}): Task => ({ ...emptyTask(of), id: `t${n++}` as TaskId, title, ...more });
const at = (place: Partial<PoolPlace>): PoolPlace => ({ ...EVERYWHERE, ...place });

const tasks = [
	task('Finish the chapter', uni, { day: today, projectId: thesis.id }),
	task('Print the poster', uni, { projectId: thesis.id, tags: ['urgent'] }),
	task('Book the room', club, { day: today + 1, projectId: dinner.id }),
	task('Buy a present', home, { projectId: dinnerHome.id }),
	task('Call the plumber', home, { day: today - 2 }),
	task('Old thing', home, { tags: ['gone'], done: true })
];
const pool = new Pool(spaces, projects, tasks, 'Ada');
const line = (text: string) => new PoolLine(text, atTime(today, 9 * 60));
const target = (text: string, place = EVERYWHERE, picked: SpaceId | null = null) => pool.targetOf(line(text), place, picked)!;
const titles = (list: Task[]) => list.map((t) => t.title);

describe('the projects after "#"', () => {
	it('are the projects, and those of one name are one', () => {
		const t = new Map(pool.tags.map((x) => [x.key, x]));
		// the tags of before, and the ones of tasks all done, are not among them
		expect([...t.keys()].sort()).toEqual(['charitydinner', 'exam', 'thesis']);
		const d = t.get('charitydinner')!;
		expect(d.spaces).toEqual([club, home]);
		expect(openIn(d, null)).toBe(2);
		expect(openIn(d, home)).toBe(1);
		expect(d.slug).toBe('Charity-dinner');
	});

	it('come with the most to do first, there where one is', () => {
		const order = (list: Task[], place = EVERYWHERE) => new Pool(spaces, projects, list).tagsIn(place).map((t) => t.key);
		const studying = [...tasks, ...[0, 1, 2].map((i) => task(`Exercise ${i}`, uni, { projectId: exam.id }))];
		expect(order(studying)).toEqual(['exam', 'thesis', 'charitydinner']);
		expect(order(studying.map((t) => (t.projectId === exam.id ? { ...t, done: true } : t))).at(-1)).toBe('exam');
		expect(order(studying, at({ space: uni }))).toEqual(['exam', 'thesis']);
	});

	it('count what their page lists', () => {
		const counted = new Pool(spaces, [thesis], [...tasks, task('Draw the figures', uni, { projectId: thesis.id, parentId: tasks[0].id })], 'Ada');
		expect(openIn(counted.tag('thesis')!, null)).toBe(2);
		expect(counted.tasksIn(at({ tag: 'thesis' }))).toHaveLength(2);
	});

	it('have the tasks of the project only', () => {
		expect(pool.tasksIn(at({ tag: 'thesis' }))).toHaveLength(2);
		expect(pool.tasksIn({ space: home, tag: 'charitydinner' })).toHaveLength(1);
		expect(pool.tasksIn(at({ tag: 'urgent' }))).toEqual([]);
	});

	it('stay chosen only while they are there', () => {
		expect(pool.tagsIn(at({ tag: 'thesis' }))).toEqual(pool.tagsIn(EVERYWHERE));
		expect(pool.stillThere({ space: uni, tag: 'exam' })).toEqual({ space: uni, tag: 'exam' });
		// gone, or of another space
		expect(pool.stillThere(at({ tag: 'gone' }))).toEqual(EVERYWHERE);
		expect(pool.stillThere({ space: home, tag: 'thesis' })).toEqual(at({ space: home }));
	});
});

describe('where a line goes', () => {
	it('is where its project is', () => {
		expect(target('Read #thesis')).toMatchObject({ space: { id: uni }, name: 'Thesis', fresh: false });
		// a project in more than one space goes to a private one: never by chance where others see it
		expect(target('Wine #charity-dinner').space.id).toBe(home);
		// unless one is there, or says so
		expect(target('Wine #charity-dinner', at({ space: club })).space.id).toBe(club);
		expect(target('Wine #charity-dinner', EVERYWHERE, club).space.id).toBe(club);
		// a project that isn't where one is goes to its own space
		expect(target('Read #thesis', at({ space: home })).space.id).toBe(uni);
	});

	it('is a private space with nothing said', () => {
		expect(target('Buy milk').space.id).toBe(uni);
		expect(pool.targetOf(line('Buy milk'), EVERYWHERE, null, home)!.space.id).toBe(home);
		expect(pool.targetOf(line('Buy milk'), EVERYWHERE, null, club)!.space.id).toBe(uni);
		expect(target('Buy milk', at({ space: club })).space.id).toBe(club);
		expect(target('Buy milk').name).toBeNull();
	});

	it('is the space of the person it is for, and a new project is new', () => {
		expect(target('Skis #winter')).toMatchObject({ name: 'winter', fresh: true });
		expect(target('Poster @luca').space.id).toBe(club);
		// the user is in every space
		expect(target('Poster @ada').space.id).toBe(uni);
	});

	it('takes a hash as a project even when it is called like a space', () => {
		expect(target('Buy milk #personal')).toMatchObject({ name: 'personal', fresh: true });
	});

	it('is about the project chosen', () => {
		expect(target('Buy glasses', at({ tag: 'thesis' }))).toMatchObject({ space: { id: uni }, name: 'Thesis' });
	});
});

describe('what is found', () => {
	const find = (text: string, place = EVERYWHERE) => pool.find(line(text), place);

	it('is looked for where one is, then elsewhere', () => {
		expect(find('plumb').kind).toBe('here');
		expect(find('plumber', at({ space: uni })).kind).toBe('elsewhere');
		expect(titles(find('plumber', at({ space: uni })).tasks)).toEqual(['Call the plumber']);
		expect(find('ask plumber again').kind).toBe('near');
		expect(find('Skis').kind).toBe('nothing');
		// the space and the project are words of a task too; accents and capitals don't matter
		expect(find('chàpter university').tasks).toHaveLength(1);
		expect(find('the').tags.map((t) => t.key)).toEqual(['thesis']);
		expect(find('uni').spaces.map((s) => s.name)).toEqual(['University']);
	});

	it('is what is on a day written alone', () => {
		expect(titles(find('tomorrow').tasks)).toEqual(['Book the room']);
	});
});

describe('the list', () => {
	it('has a subtask with its task unless it has its own day', () => {
		const parent = task('Move house');
		const p = new Pool(spaces, [], [parent, task('Boxes', home, { parentId: parent.id }), task('Van', home, { day: today, parentId: parent.id })]);
		expect(titles(p.tasksIn(EVERYWHERE))).toEqual(['Move house', 'Van']);
		expect(titles(p.subtasksOf(parent.id))).toEqual(['Boxes', 'Van']);
	});

	it('gives its numbers', () => {
		const s = statsIn(pool, today);
		expect([s.today, s.overdue, s.toDo, s.done]).toEqual([1, 1, 5, 1]);
		expect(s.spaces.map((x) => `${x.space.name} ${x.done}/${x.all}`)).toEqual(['Club 0/1', 'University 0/2', 'Personal 1/3']);
	});

	it('goes by time', () => {
		const s = poolSections(
			[
				task('done', home, { done: true }),
				task('none'),
				task('feb', home, { day: dateOf(2027, 2, 1) }),
				task('next', home, { day: today + 8 }),
				task('sunday', home, { day: today + 4 }),
				task('later today', home, { day: today, time: '6:00 PM' }),
				task('urgent today', home, { day: today, prio: 1 }),
				task('early today', home, { day: today, time: '9:00 AM' }),
				task('late', home, { day: today - 1 }),
				task('due', home, { deadline: today + 1 })
			],
			today
		);
		expect(s.map((x) => x.key)).toEqual(['overdue', 'today', 'tomorrow', 'thisWeek', 'nextWeek', `month${2027 * 12 + 1}`, 'noDate', 'done']);
		expect(titles(s[1].tasks)).toEqual(['early today', 'later today', 'urgent today']);
		expect(titles(s[2].tasks)).toEqual(['due']);
	});

	const said = (p: Pool, by: TaskGrouping) => sectionsIn(p, EVERYWHERE, by, today).map((s: PoolSection) => `${s.key} ${s.tasks.length}`);

	it('has the projects with most to do first, and leaves nothing out', () => {
		const list = [
			task('Exercise', uni, { projectId: exam.id }),
			task('Chapter 1', uni, { projectId: thesis.id }),
			task('Chapter 2', uni, { projectId: thesis.id }),
			task('Milk'),
			task('Bread'),
			task('Eggs'),
			task('Cover', uni, { projectId: thesis.id, done: true })
		];
		const p = new Pool(spaces, projects, list);
		expect(said(p, 'project')).toEqual(['#thesis 2', '#exam 1', '# 3', 'done 1']);
		// two more of the other, and they change places
		const more = new Pool(spaces, projects, [...list, ...[0, 1].map((i) => task(`Exercise ${i}`, uni, { projectId: exam.id }))]);
		expect(said(more, 'project')).toEqual(['#exam 3', '#thesis 2', '# 3', 'done 1']);
		for (const by of TASK_GROUPINGS) expect(sectionsIn(p, EVERYWHERE, by, today).reduce((k, s) => k + s.tasks.length, 0)).toBe(list.length);
	});

	it('goes by day in each priority and person', () => {
		const p = new Pool(
			spaces,
			[],
			[
				task('Someday', home, { prio: 1 }),
				task('Late', home, { day: today - 1, prio: 1 }),
				task('Plain'),
				task('Hall', club, { day: today, who: 'Luca' }),
				task('Wine', club, { who: 'Marta', prio: 2 }),
				task('Glasses', club, { who: 'Marta' })
			]
		);
		expect(said(p, 'priority')).toEqual(['!1 2', '!2 1', '!4 3']);
		expect(titles(sectionsIn(p, EVERYWHERE, 'priority', today)[0].tasks)).toEqual(['Late', 'Someday']);
		expect(said(p, 'person')).toEqual(['@ 3', '@Marta 2', '@Luca 1']);
	});

	it('narrowed to some tasks is as a pool of those alone, however it is divided', () => {
		// a day, an hour, a project, a person and a parent now and then, each at its own pace
		const every = Array.from({ length: 400 }, (_, i) =>
			task(`Task ${i}`, [uni, home, club][i % 3], {
				day: i % 4 === 0 ? null : today + ((i * 7) % 60) - 9,
				deadline: i % 5 === 0 ? today + ((i * 3) % 40) - 4 : null,
				time: i % 6 === 0 ? `${1 + (i % 11)}:00 PM` : '',
				prio: 1 + ((i * 5) % 4),
				projectId: i % 7 === 0 ? null : [thesis, dinnerHome, dinner][i % 3].id,
				who: i % 3 === 2 ? ['', 'Luca', 'Marta'][i % 4 % 3] : '',
				done: i % 9 === 0
			})
		).map((t, i, all) => (i % 10 === 1 ? { ...t, parentId: all[i - 1].id } : t));
		const whole = new Pool(spaces, projects, every, 'Ada');
		const urgent = (t: Task) => t.prio <= 2;
		for (const place of [EVERYWHERE, at({ space: uni }), at({ tag: 'charitydinner' }), at({ space: club, tag: 'charitydinner' })]) {
			for (const by of TASK_GROUPINGS) {
				const narrowed = sectionsIn(whole.only(urgent), place, by, today);
				expect(narrowed).toEqual(sectionsIn(new Pool(spaces, projects, every.filter(urgent), 'Ada'), place, by, today));
				expect(narrowed.flatMap((s) => titles(s.tasks)).sort()).toEqual(titles(whole.only(urgent).tasksIn(place)).sort());
			}
			expect(sectionsIn(whole, place, 'day', today)).toEqual(poolSections(whole.tasksIn(place), today));
		}
	});

	it('is offered only what divides it', () => {
		expect(groupingsIn(pool, EVERYWHERE)).toEqual(TASK_GROUPINGS);
		// of one project there are no projects; a space of one's own has nobody else
		expect(groupingsIn(pool, { space: home, tag: 'charitydinner' })).toEqual(['day', 'priority']);
		expect(groupingsIn(pool, at({ space: uni }))).toEqual(['day', 'project', 'priority']);
		expect(groupingsIn(new Pool(spaces.slice(1)), EVERYWHERE)).toEqual(['day', 'priority']);
	});
});
