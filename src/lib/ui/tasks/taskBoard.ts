import { projectIconName } from '$lib/ui/projects/projectIcons';
import type { SpaceId, TaskId } from '$lib/data/ids';
import type { Project } from '$lib/data/projects/Project';
import type { Space } from '$lib/data/spaces/Space';
import { ME, type Task } from '$lib/data/tasks/Task';
import { prioLabel, prioMarks } from '$lib/logic/tasks/TaskLanguage';
import { timeOf } from '$lib/logic/tasks/reminders';
import { plannedOn, startsAt, statusAt } from '$lib/logic/tasks/tasks';
import { dateLabel, type LocalDate, type LocalDateTime } from '$lib/logic/time';

/** What the columns of the board are: where a task is, when, how urgent, in which project, whose, in which space. */
export type BoardGroup = 'status' | 'day' | 'priority' | 'project' | 'who' | 'space';

export const BOARD_GROUPS: { value: BoardGroup; label: string }[] = [
	{ value: 'status', label: 'Status' },
	{ value: 'day', label: 'Date' },
	{ value: 'priority', label: 'Priority' },
	{ value: 'project', label: 'Project' },
	{ value: 'who', label: 'Assigned to' },
	{ value: 'space', label: 'Space' }
];

export function boardGroupOf(v: string | null | undefined): BoardGroup {
	return BOARD_GROUPS.some((g) => g.value === v) ? (v as BoardGroup) : 'status';
}

/** A card of the board: a task, with what is said of it beside its own fields. */
export interface BoardCard {
	key: TaskId;
	task: Task;
	space: Space;
	/** In "all spaces": the space's name on it. */
	showSpace: boolean;
	projectName: string | null;
	/** The icon of its project's (Icon.svelte's name), with [projectName]. */
	projectIcon: string;
	/** Its subtasks' [done, total], when it has some. */
	progress: [number, number] | null;
	/** A subtask: its parent's title. */
	parentTitle: string | null;
	inProgress: boolean;
}

export interface BoardColumn {
	key: string;
	label: string;
	/** Under its name: a day's date, a project's space in all spaces, a priority's marks. */
	sub: string;
	icon: string;
	/** Whose colours it has: a project's space, a space. */
	space: Space | null;
	/** Its tasks, in the order of their cards. */
	tasks: Task[];
	/**
	 * The card of one of its tasks, made when it is drawn (a column draws a few of thousands), and the same one each
	 * time for the same task.
	 */
	card: (t: Task) => BoardCard;
	/** Whether a card can be put in it at all: no task is put among the overdue ones, or in "Next 7 days". */
	open: boolean;
}

export interface BoardInputs {
	group: BoardGroup;
	/** The tasks that pass the filters, in list order. */
	visible: Task[];
	all: Task[];
	spaces: Space[];
	projects: Project[];
	/** The space shown, or null for all of them. */
	space: SpaceId | null;
	/** A project (or a space's inbox) picked: its name isn't repeated on each card. */
	projectPicked: boolean;
	today: LocalDate;
	now: LocalDateTime;
}

const NO_PROJECT_KEY = 'none';

/** The key of the column of who [who] is ("w:me", "w:Luca", "w:" for nobody). */
export function whoKey(who: string): string {
	return `w:${who}`;
}

/** The column [t] is in, for [group]. */
export function columnOf(group: BoardGroup, t: Task, today: LocalDate, now: LocalDateTime): string {
	switch (group) {
		case 'status':
			return statusAt(t, now);
		case 'priority':
			return `p${t.prio >= 1 && t.prio <= 3 ? t.prio : 4}`;
		case 'day':
			if (t.day == null) return 'none';
			if (t.day < today) return t.done ? 'earlier' : 'overdue';
			if (t.day === today) return 'today';
			if (t.day === today + 1) return 'tomorrow';
			return t.day - today <= 6 ? 'week' : 'later';
		case 'project':
			return t.projectId ?? NO_PROJECT_KEY;
		case 'who':
			return whoKey(t.who);
		case 'space':
			return t.space;
	}
}

/** The columns of [group], in their order, empty; [present] the keys some task is in (columns shown only then). */
function columnsOf(input: BoardInputs, present: Set<string>): BoardColumn[] {
	const { group, spaces, projects, space, today } = input;
	const col = (key: string, label: string, icon: string, extra: Partial<BoardColumn> = {}): BoardColumn => ({
		key,
		label,
		sub: '',
		icon,
		space: null,
		tasks: [],
		card: () => {
			throw new Error('a card of an empty column');
		},
		open: true,
		...extra
	});
	const shownSpaces = space ? spaces.filter((s) => s.id === space) : spaces;
	switch (group) {
		case 'status':
			return [col('Todo', 'To do', 'taskCircle'), col('InProgress', 'In progress', 'play'), col('Done', 'Completed', 'check')];
		case 'priority':
			return [1, 2, 3, 4].map((p) => col(`p${p}`, p < 4 ? prioLabel(p).slice(prioMarks(p).length + 1) : 'No priority', 'flag', { sub: prioMarks(p) }));
		case 'day': {
			const all = [
				col('none', 'No date', 'inbox'),
				col('earlier', 'Earlier', 'history', { sub: 'completed', open: false }),
				col('overdue', 'Overdue', 'warning', { open: false }),
				col('today', 'Today', 'calendar', { sub: dateLabel(today) }),
				col('tomorrow', 'Tomorrow', 'calendar', { sub: dateLabel(today + 1) }),
				col('week', 'Next 7 days', 'calendar', { sub: `${dateLabel(today + 2)} – ${dateLabel(today + 6)}`, open: false }),
				col('later', 'Later', 'calendar', { sub: `from ${dateLabel(today + 7)}` })
			];
			// the past is a column only when something is there
			return all.filter((c) => (c.key !== 'earlier' && c.key !== 'overdue') || present.has(c.key));
		}
		case 'project': {
			const byId = new Map(spaces.map((s) => [s.id, s]));
			return [
				col(NO_PROJECT_KEY, 'No project', 'inbox'),
				...shownSpaces.flatMap((s) =>
					projects
						.filter((p) => p.space === s.id)
						.map((p) => col(p.id, p.name, projectIconName(p.icon), { sub: space ? '' : (byId.get(p.space)?.name ?? ''), space: s }))
				)
			];
		}
		case 'who': {
			const people: string[] = [];
			for (const s of shownSpaces) for (const p of s.people) if (!people.includes(p.name)) people.push(p.name);
			// somebody no longer among the space's people still has tasks: a column of their own, as the editor keeps them
			for (const key of present) {
				const name = key.slice(2);
				if (name !== '' && name !== ME && !people.includes(name)) people.push(name);
			}
			return [col(whoKey(ME), 'You', 'person'), ...people.map((p) => col(whoKey(p), p, 'person')), col(whoKey(''), 'Nobody', 'person')];
		}
		case 'space':
			return shownSpaces.map((s) => col(s.id, s.name, 'layers', { space: s }));
	}
}

/** A day after any (epoch days): where the tasks without a date go, at the end. */
const NO_DAY = 999_999;

/**
 * Where a card goes in its column, as one number (compared thousands of times, so worked out once): by day and time,
 * those without a date last, then priority; the sort is stable, so the same key keeps list order. Completed ones the
 * latest day first.
 */
function sortKey(t: Task, newestFirst: boolean): number {
	const day = t.day == null ? NO_DAY : newestFirst ? NO_DAY - 1 - t.day : t.day;
	return (day * 1441 + (timeOf(t.time) ?? -1) + 1) * 5 + t.prio;
}

interface Progress {
	byId: Map<TaskId, Task>;
	progress: Map<TaskId, [number, number]>;
}

/** What doesn't change with the columns, read once per list of tasks (a new list comes after every change). */
const indexes = new WeakMap<Task[], Progress>();

function progressOf(all: Task[]): Progress {
	let index = indexes.get(all);
	if (index) return index;
	const byId = new Map<TaskId, Task>();
	const progress = new Map<TaskId, [number, number]>();
	for (const t of all) {
		byId.set(t.id, t);
		if (t.parentId == null) continue;
		const p = progress.get(t.parentId);
		if (p) {
			p[0] += t.done ? 1 : 0;
			p[1]++;
		} else progress.set(t.parentId, [t.done ? 1 : 0, 1]);
	}
	index = { byId, progress };
	indexes.set(all, index);
	return index;
}

/**
 * The board: the columns of [group], each with the tasks in it as cards. Every task that passes the filters is a card,
 * a subtask too (with its parent's title): it is in the column of its own status, day, priority…
 */
export function taskBoard(input: BoardInputs): BoardColumn[] {
	const { group, visible, all, spaces, projects, space, projectPicked, today, now } = input;
	const spaceById = new Map(spaces.map((s) => [s.id, s]));
	const projectNames = new Map(projects.map((p) => [p.id as string, p.name]));
	const projectIcons = new Map(projects.map((p) => [p.id as string, p.icon]));
	// each task's place in its column, and the columns as indexes of [visible]: numbers, not an object for each task
	const at = new Float64Array(visible.length);
	const keyed = new Map<string, number[]>();
	for (let i = 0; i < visible.length; i++) {
		const t = visible[i];
		if (!spaceById.has(t.space)) continue;
		let key = columnOf(group, t, today, now);
		// a project that is no longer one: the task has none
		if (group === 'project' && !projectNames.has(key)) key = NO_PROJECT_KEY;
		let list = keyed.get(key);
		if (!list) keyed.set(key, (list = []));
		list.push(i);
		at[i] = sortKey(t, key === 'Done' || key === 'earlier');
	}
	// the cards, made only for the tasks drawn
	const made = new Map<TaskId, BoardCard>();
	const card = (t: Task): BoardCard => {
		let c = made.get(t.id);
		if (c?.task === t) return c;
		const { byId, progress } = progressOf(all);
		c = {
			key: t.id,
			task: t,
			space: spaceById.get(t.space)!,
			showSpace: space == null,
			projectName: !projectPicked && group !== 'project' && t.projectId ? (projectNames.get(t.projectId) ?? null) : null,
			projectIcon: projectIconName(t.projectId ? projectIcons.get(t.projectId) : null),
			progress: progress.get(t.id) ?? null,
			parentTitle: t.parentId ? (byId.get(t.parentId)?.title ?? null) : null,
			inProgress: statusAt(t, now) === 'InProgress'
		};
		made.set(t.id, c);
		return c;
	};
	const columns = columnsOf(input, new Set(keyed.keys()));
	for (const c of columns) {
		const list = keyed.get(c.key);
		c.tasks = list ? list.sort((a, b) => at[a] - at[b] || a - b).map((i) => visible[i]) : [];
		c.card = card;
	}
	return columns;
}

/**
 * Whether [t] can be put in [column] by dropping it there (not where it is already): a project or a person of another
 * space can't have it, a habit always has a day, and a task whose time has come is in progress whatever is done to it.
 */
export function canMove(group: BoardGroup, column: BoardColumn, t: Task, spaces: Space[], today: LocalDate, now: LocalDateTime): boolean {
	if (!column.open || columnOf(group, t, today, now) === column.key) return false;
	switch (group) {
		case 'status': {
			if (column.key === 'Done') return !t.done;
			if (column.key === 'InProgress') return true;
			const s = startsAt(t);
			return s == null || s > now;
		}
		case 'priority':
		case 'space':
			return true;
		case 'day':
			return column.key !== 'none' || t.recurrence == null;
		case 'project':
			return column.key === NO_PROJECT_KEY ? t.projectId != null : column.space?.id === t.space;
		case 'who': {
			const who = column.key.slice(2);
			return who === '' || who === ME || (spaces.find((s) => s.id === t.space)?.people.some((p) => p.name === who) ?? false);
		}
	}
}

/**
 * [t] as it is once put in [column]: 'complete' when it is the column of completed tasks (completing has its own rule,
 * and may ask about the subtasks). A task moved to another space leaves its project, its parent and its note, as in
 * the editor.
 */
export function movedTo(group: BoardGroup, column: BoardColumn, t: Task, today: LocalDate): Task | 'complete' {
	const key = column.key;
	switch (group) {
		case 'status':
			return key === 'Done' ? 'complete' : { ...t, done: false, started: key === 'InProgress' };
		case 'priority':
			return { ...t, prio: Number(key.slice(1)) };
		case 'day':
			return plannedOn(t, key === 'today' ? today : key === 'tomorrow' ? today + 1 : key === 'later' ? today + 7 : null, today);
		case 'project':
			return { ...t, projectId: key === NO_PROJECT_KEY ? null : (key as Task['projectId']) };
		case 'who':
			return { ...t, who: key.slice(2) };
		case 'space':
			return { ...t, space: key as SpaceId, projectId: null, parentId: null, noteId: null };
	}
}
