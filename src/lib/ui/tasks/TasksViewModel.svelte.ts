import type { AppContainer } from '$lib/app/AppContainer';
import { celebrateDone } from '$lib/ui/components/celebrate';
import type { NoteId, ProjectId, SpaceId, TaskId } from '$lib/data/ids';
import type { NoteHeader } from '$lib/data/notes/Note';
import type { Place } from '$lib/data/places/Place';
import type { Project } from '$lib/data/projects/Project';
import { DEFAULT_SETTINGS, settingsFromRows, type AppSettings } from '$lib/data/settings/AppSettings';
import type { Space } from '$lib/data/spaces/Space';
import { ME, type Task } from '$lib/data/tasks/Task';
import { TaskParse } from '$lib/logic/tasks/TaskLanguage';
import {
	NO_PROJECT,
	NO_TASK_FILTERS,
	anyTaskFilter,
	taskFiltersFromRows,
	taskFiltersToRows,
	taskMatches,
	type TaskFilters
} from '$lib/logic/tasks/TaskFilters';
import { childrenOf, descendantsOf } from '$lib/logic/tasks/tasks';
import type { Scope } from '$lib/ui/navigation';
import type { LocalDate, LocalDateTime } from '$lib/logic/time';
import { taskBoard, type BoardColumn, type BoardGroup } from './taskBoard';
import { taskRows, type TaskListRow } from './taskRows';

/** The quick filters of the header: each one a filter of Tasks, as the design shows them. */
export type QuickFilter = 'today' | 'week' | 'mine';

/** The part of the state that filtering the tasks gives: worked out again only when it can have changed. */
interface ListPart {
	today: LocalDate;
	filters: TaskFilters;
	space: Space | null;
	project: Project | null;
	rows: TaskListRow[];
	/** The board's columns, when the tasks are shown as one. */
	board: BoardColumn[] | null;
	openCount: number;
}

export interface TaskDetailState {
	task: Task;
	space: Space;
	project: Project | null;
	parent: Task | null;
	subtasks: Task[];
	note: NoteHeader | null;
}

export interface TasksUiState {
	loaded: boolean;
	title: string;
	subtitle: string;
	rows: TaskListRow[];
	/** The columns of the board, or null when the tasks are a list. */
	board: BoardColumn[] | null;
	/** What the board's columns are, when it is one. */
	group: BoardGroup | null;
	openCount: number;
	/** The space shown (its colours), or null for all. */
	space: Space | null;
	filters: TaskFilters;
	quick: QuickFilter | null;
	moreFilters: boolean;
	selected: TaskDetailState | null;
	spaces: Space[];
	projects: Project[];
	places: Place[];
	notes: NoteHeader[];
	settings: AppSettings;
	allTasks: Task[];
	today: number;
}

/** Tasks (ui/tasks/TasksViewModel.kt): the list of a scope, its filters, the task open beside it. */
export class TasksViewModel {
	uiState = $state.raw<TasksUiState>({
		loaded: false,
		title: 'All tasks',
		subtitle: '',
		rows: [],
		board: null,
		group: null,
		openCount: 0,
		space: null,
		filters: NO_TASK_FILTERS,
		quick: null,
		moreFilters: false,
		selected: null,
		spaces: [],
		projects: [],
		places: [],
		notes: [],
		settings: DEFAULT_SETTINGS,
		allTasks: [],
		today: 0
	});

	private tasks: Task[] = [];
	private spaces: Space[] = [];
	private projects: Project[] = [];
	private places: Place[] = [];
	private notes: NoteHeader[] = [];
	private values: Record<string, string> = {};
	private scope: Scope = { space: null, project: null };
	private quick: QuickFilter | null = null;
	private selectedId: TaskId | null = null;
	private noteFilter: NoteId | null = null;
	/** What the board's columns are, or null for the list. */
	private group: BoardGroup | null = null;
	private expanded = new Set<TaskId>();
	private got = false;
	/**
	 * The list as it was last worked out, and whether something it depends on has changed since. Moving the selection
	 * or typing in the field at the top changes neither: they don't filter 10,000 tasks and rebuild every row again.
	 */
	private list: ListPart | null = null;
	private listDirty = true;
	private readonly stops: (() => void)[] = [];
	private scheduled = false;

	constructor(private readonly app: AppContainer) {
		// the list is drawn once every flow has given its first value
		let seen = 0;
		const got = (bit: number, assign: () => void) => {
			assign();
			seen |= 1 << bit;
			this.listDirty = true;
			// the notes (for a task's link) can come after: the list doesn't wait for them
			this.got = (seen & 0b101111) === 0b101111;
			this.recompute();
		};
		this.stops.push(
			app.tasks.observeTasks().subscribe((v) => got(0, () => (this.tasks = v))),
			app.spaces.observeSpaces().subscribe((v) => got(1, () => (this.spaces = v))),
			app.projects.observeProjects().subscribe((v) => got(2, () => (this.projects = v))),
			app.places.observePlaces().subscribe((v) => got(3, () => (this.places = v))),
			app.notes.observeNoteHeaders().subscribe((v) => got(4, () => (this.notes = v))),
			app.settings.observeValues().subscribe((v) => got(5, () => (this.values = v)))
		);
	}

	dispose() {
		this.stops.forEach((s) => s());
	}

	/** Where the list is (from the address): its scope, quick filter, the task open and a note's tasks. */
	show(scope: Scope, quick: QuickFilter | null, selected: TaskId | null, note: NoteId | null) {
		const listChanged =
			scope.space !== this.scope.space || scope.project !== this.scope.project || scope.inbox !== this.scope.inbox || quick !== this.quick || note !== this.noteFilter;
		if (!listChanged && selected === this.selectedId) return;
		if (listChanged) this.listDirty = true;
		this.scope = scope;
		this.quick = quick;
		this.selectedId = selected;
		this.noteFilter = note;
		this.recompute(true);
	}

	/** The tasks as a board with columns of [group], or as the list with null. */
	showBoard(group: BoardGroup | null) {
		if (group === this.group) return;
		this.group = group;
		this.listDirty = true;
		this.recompute(true);
	}

	// ---- actions ----

	setFilters(f: TaskFilters) {
		void this.app.settings.setValues(taskFiltersToRows(f));
	}

	clearFilters() {
		this.setFilters(NO_TASK_FILTERS);
	}

	toggleExpanded(id: TaskId) {
		if (this.expanded.has(id)) this.expanded.delete(id);
		else this.expanded.add(id);
		this.listDirty = true;
		this.recompute(true);
	}

	/** Ticks or unticks; a completion can be undone. Returns how to undo it. */
	async toggle(id: TaskId, withSubtasks = false): Promise<(() => Promise<void>) | null> {
		const before = [this.tasks.find((t) => t.id === id), ...descendantsOf(this.tasks, id)].filter((t): t is Task => !!t);
		const t = before[0];
		if (!t) return null;
		if (withSubtasks) await this.app.tasks.completeTree(id);
		else await this.app.tasks.toggle(id);
		if (!t.done) celebrateDone(t.prio);
		return t.done ? null : () => this.app.tasks.restore(before);
	}

	/** Whether completing [id] should ask about its open subtasks first. */
	hasOpenSubtasks(id: TaskId): boolean {
		const t = this.tasks.find((x) => x.id === id);
		return !!t && !t.done && descendantsOf(this.tasks, id).some((d) => !d.done);
	}

	hasSubtasks(id: TaskId): boolean {
		return childrenOf(this.tasks, id).length > 0;
	}

	update(task: Task) {
		return this.app.tasks.update(task);
	}

	/**
	 * Saves [moved], a change to [t] made by putting it in a column of the board; returns how to put it back as it was,
	 * with its subtasks (a new project or space takes them along).
	 */
	async place(t: Task, moved: Task): Promise<() => Promise<void>> {
		const before = [t, ...descendantsOf(this.tasks, t.id)];
		await this.app.tasks.update(moved);
		return () => this.app.tasks.restore(before);
	}

	moveToTomorrow(id: TaskId) {
		return this.app.tasks.moveToTomorrow(id);
	}

	setStarted(id: TaskId, started: boolean) {
		return this.app.tasks.setStarted(id, started);
	}

	setParent(child: TaskId, parent: TaskId | null) {
		return this.app.tasks.setParent(child, parent);
	}

	/** Moves a task (with its subtasks, or leaving them a level up) to the trash; returns how to put it back. */
	async delete(id: TaskId, withSubtasks: boolean): Promise<(() => Promise<void>) | null> {
		const entry = withSubtasks ? await this.app.tasks.deleteTree(id) : await this.app.tasks.deleteKeepingSubtasks(id);
		return entry == null ? null : async () => void (await this.app.trash.restore(entry));
	}

	addSubtask(parent: Task, text: string) {
		const settings = settingsFromRows(this.values);
		const p = new TaskParse(text, this.places.map((x) => x.name), this.app.clock.now(), settings.dayParts);
		return this.app.tasks.add({ ...p.toTask(parent.space), parentId: parent.id }, p.projectToken);
	}

	// ---- state ----

	private recompute(now = false) {
		if (!this.got) return;
		if (now) return this.compute();
		// a burst of changes (a write, then its echo) draws once
		if (this.scheduled) return;
		this.scheduled = true;
		queueMicrotask(() => {
			this.scheduled = false;
			this.compute();
		});
	}

	private compute() {
		const today = this.app.clock.today();
		const nowMoment = this.app.clock.now();
		const settings = settingsFromRows(this.values);
		// a new day moves tasks between Today, Tomorrow and Overdue: the list is worked out again
		if (this.listDirty || this.list == null || this.list.today !== today) {
			this.list = this.computeList(today, nowMoment);
			this.listDirty = false;
		}
		const { filters, space, project, rows, board, openCount } = this.list;
		const note = this.noteFilter ? this.notes.find((n) => n.id === this.noteFilter) : null;
		const inbox = this.scope.inbox === true && space != null;
		const title = note ? note.title : project ? project.name : inbox ? 'Inbox' : space ? space.name : 'All tasks';
		const subtitle =
			`${openCount} open` +
			(note ? ' · from this note' : project || inbox ? ` · ${space?.name ?? ''}` : space ? '' : ' · all spaces');
		const selectedTask = this.selectedId ? this.tasks.find((t) => t.id === this.selectedId) : undefined;
		let selected: TaskDetailState | null = null;
		if (selectedTask) {
			const sp = this.spaces.find((s) => s.id === selectedTask.space);
			if (sp) {
				selected = {
					task: selectedTask,
					space: sp,
					project: this.projects.find((p) => p.id === selectedTask.projectId) ?? null,
					parent: selectedTask.parentId ? (this.tasks.find((t) => t.id === selectedTask.parentId) ?? null) : null,
					subtasks: childrenOf(this.tasks, selectedTask.id),
					note: selectedTask.noteId ? (this.notes.find((n) => n.id === selectedTask.noteId) ?? null) : null
				};
			}
		}
		this.uiState = {
			loaded: true,
			title,
			subtitle,
			rows,
			board,
			group: this.group,
			openCount,
			space,
			filters,
			quick: this.quick,
			moreFilters: anyTaskFilter({ ...filters, hideDone: filters.hideDone }),
			selected,
			spaces: this.spaces,
			projects: this.projects,
			places: this.places,
			notes: this.notes,
			settings,
			allTasks: this.tasks,
			today
		};
	}

	/** The filtered tasks as rows, and what the header says about them. */
	private computeList(today: LocalDate, nowMoment: LocalDateTime): ListPart {
		const saved = taskFiltersFromRows(this.values);
		const space = this.spaces.find((s) => s.id === this.scope.space) ?? null;
		const project = this.projects.find((p) => p.id === this.scope.project) ?? null;
		// a project or a person picked in another space counts as any
		const projectIds = new Set(this.projects.filter((p) => !space || p.space === space.id).map((p) => p.id as string));
		const people = new Set(space ? space.people.map((p) => p.name) : this.spaces.flatMap((s) => s.people.map((p) => p.name)));
		const filters: TaskFilters = {
			...saved,
			project: saved.project == null || saved.project === '' || projectIds.has(saved.project) ? saved.project : null,
			who: saved.who == null || saved.who === '' || saved.who === ME || people.has(saved.who) ? saved.who : null
		};
		const effective: TaskFilters = {
			...filters,
			project: project ? project.id : this.scope.inbox ? NO_PROJECT : filters.project,
			day: this.quick === 'today' ? 'Today' : this.quick === 'week' ? 'Week' : filters.day,
			who: this.quick === 'mine' ? ME : filters.who,
			// on a board by status the completed tasks are a column: "Hide completed" is for the list and other boards
			hideDone: filters.hideDone && this.group !== 'status'
		};
		const visible = this.visibleFor(effective, space, today, nowMoment);
		const board = this.group == null ? null : this.boardFor(this.group, visible, space, project != null || this.scope.inbox === true, today, nowMoment);
		const rows: TaskListRow[] = board
			? []
			: taskRows({
					visible,
					all: this.tasks,
					spaces: new Map(this.spaces.map((s) => [s.id, s])),
					projectNames: new Map(this.projects.map((p) => [p.id, p.name])),
					projectIcons: new Map(this.projects.filter((p) => p.icon).map((p) => [p.id, p.icon])),
					space: space?.id ?? null,
					projectPicked: project != null || this.scope.inbox === true,
					expanded: this.expanded,
					today,
					now: nowMoment
				});
		const openCount = visible.filter((t) => !t.done).length;
		return { today, filters, space, project, rows, board, openCount };
	}

	/**
	 * The tasks of [space] that pass [f], kept for the same tasks, filters and minute: the board asks for them again at
	 * each change of its columns (and by status with the completed ones), and 10,000 tasks are not filtered again for it.
	 */
	private visibleFor(f: TaskFilters, space: Space | null, today: LocalDate, now: LocalDateTime): Task[] {
		const key = JSON.stringify([f, space?.id ?? null, this.noteFilter, today, now]);
		const kept = this.visibleKept.find((k) => k.tasks === this.tasks && k.key === key);
		if (kept) return kept.visible;
		const visible = this.tasks.filter(
			(t) => (!space || t.space === space.id) && (!this.noteFilter || t.noteId === this.noteFilter) && taskMatches(f, t, today, now)
		);
		// with completed tasks and without (a board by status and the others): two
		this.visibleKept = [{ tasks: this.tasks, key, visible }, ...this.visibleKept.filter((k) => k.tasks === this.tasks)].slice(0, 2);
		return visible;
	}
	private visibleKept: { tasks: Task[]; key: string; visible: Task[] }[] = [];

	/** The columns of [group] for [visible], kept while nothing they come from changes: going back to them is at once. */
	private boardFor(group: BoardGroup, visible: Task[], space: Space | null, projectPicked: boolean, today: LocalDate, now: LocalDateTime): BoardColumn[] {
		const from = [visible, this.spaces, this.projects, space?.id ?? null, projectPicked, today, now] as const;
		const kept = this.boardKept.get(group);
		if (kept && kept.from.every((x, i) => x === from[i])) return kept.columns;
		const columns = taskBoard({ group, visible, all: this.tasks, spaces: this.spaces, projects: this.projects, space: space?.id ?? null, projectPicked, today, now });
		// only boards of the same tasks are worth keeping
		for (const [g, k] of this.boardKept) if (k.from[1] !== this.spaces || k.from[2] !== this.projects || !this.visibleKept.some((v) => v.visible === k.from[0])) this.boardKept.delete(g);
		this.boardKept.set(group, { from, columns });
		return columns;
	}
	private boardKept = new Map<BoardGroup, { from: readonly unknown[]; columns: BoardColumn[] }>();

	/** The project of a space by id, for the editor. */
	projectsOf(space: SpaceId): Project[] {
		return this.projects.filter((p) => p.space === space);
	}

	/** Whether a project id is still one. */
	hasProject(id: ProjectId | null): boolean {
		return id == null || this.projects.some((p) => p.id === id);
	}
}
