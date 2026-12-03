import type { AppContainer } from '$lib/app/AppContainer';
import { celebrateDone } from '$lib/ui/components/celebrate';
import type { ProjectId, SpaceId, TaskId } from '$lib/data/ids';
import type { NoteHeader } from '$lib/data/notes/Note';
import type { Place } from '$lib/data/places/Place';
import type { Project } from '$lib/data/projects/Project';
import { DEFAULT_SETTINGS, type AppSettings } from '$lib/data/settings/AppSettings';
import type { Space } from '$lib/data/spaces/Space';
import type { Task } from '$lib/data/tasks/Task';
import { calendarEntries, type CalendarEntry } from '$lib/logic/calendar/calendar';
import { hidesTask, NO_OTHERS, type OthersTasks } from '$lib/logic/tasks/othersTasks';
import { TaskParse } from '$lib/logic/tasks/TaskLanguage';
import { childrenOf, descendantsOf } from '$lib/logic/tasks/tasks';
import { clockLabel, dateOf, dayOfMoment, mondayOf, partsOf, plusMonths, type LocalDate, type LocalDateTime, type LocalTime } from '$lib/logic/time';
import { ALL, type Scope } from '$lib/ui/navigation';
import type { TaskDetailState } from '$lib/ui/tasks/TasksViewModel.svelte';

export type CalendarMode = 'month' | 'week';

export interface CalendarUiState {
	loaded: boolean;
	today: LocalDate;
	/** The time it is, to the minute: the line of now on the week. */
	now: LocalDateTime;
	mode: CalendarMode;
	/** The first of the month shown, or the Monday of the week shown. */
	start: LocalDate;
	/** The Mondays of the weeks on the page: the month's (four to six), or the one week. */
	weeks: LocalDate[];
	/** What each day of the page has (CalendarEntry), the days with nothing left out. */
	entries: Map<LocalDate, CalendarEntry[]>;
	/** The open tasks on the days of the month or of the week (not the days of the months beside it). */
	open: number;
	spaces: Map<SpaceId, Space>;
	projectNames: Map<ProjectId, string>;
	/** The task picked, shown beside the calendar or in front of it (TaskDetail), or null. */
	selected: TaskDetailState | null;
	settings: AppSettings;
	/** What the editor of the task picked chooses from. */
	all: { tasks: Task[]; spaces: Space[]; projects: Project[]; places: Place[]; notes: NoteHeader[] };
}

const MODE_KEY = 'pallino.calendarMode';

function storedMode(): CalendarMode {
	try {
		return localStorage.getItem(MODE_KEY) === 'week' ? 'week' : 'month';
	} catch {
		return 'month';
	}
}

const firstOfMonth = (d: LocalDate) => {
	const { year, month } = partsOf(d);
	return dateOf(year, month, 1);
};

/**
 * Tasks as a calendar, on a computer (where the phone has the Timeline): a month, or a week by the hour, with the tasks
 * of the space or project picked on their days, the days they repeat on and the days they are due by. Someone else's
 * tasks are theirs ([OthersTasks]), as on the Timeline.
 */
export class CalendarViewModel {
	uiState = $state.raw<CalendarUiState>(undefined as never);

	private tasks: Task[] = [];
	private spaces: Space[] = [];
	private projects: Project[] = [];
	private places: Place[] = [];
	private notes: NoteHeader[] = [];
	private others: OthersTasks = NO_OTHERS;
	private settings: AppSettings = DEFAULT_SETTINGS;
	private selectedId: TaskId | null = null;
	private scope: Scope = ALL;
	private memberOf = new Set<SpaceId>();
	private seen = 0;
	private mode: CalendarMode = storedMode();
	/** A day of the month or week shown; null follows today. */
	private shown: LocalDate | null = null;
	private minute: ReturnType<typeof setTimeout> | undefined;
	private readonly stops: (() => void)[] = [];

	constructor(private readonly app: AppContainer) {
		const now = app.clock.now();
		const today = dayOfMoment(now);
		this.uiState = {
			loaded: false,
			today,
			now,
			mode: this.mode,
			start: this.mode === 'week' ? mondayOf(today) : firstOfMonth(today),
			weeks: [],
			entries: new Map(),
			open: 0,
			spaces: new Map(),
			projectNames: new Map(),
			selected: null,
			settings: DEFAULT_SETTINGS,
			all: { tasks: [], spaces: [], projects: [], places: [], notes: [] }
		};
		const got = (bit: number, assign: () => void) => {
			assign();
			this.seen |= 1 << bit;
			this.compute();
		};
		this.stops.push(
			app.tasks.observeTasks().subscribe((v) => got(0, () => (this.tasks = v))),
			app.spaces.observeSpaces().subscribe((v) => got(1, () => (this.spaces = v))),
			app.projects.observeProjects().subscribe((v) => got(2, () => (this.projects = v))),
			app.settings.observeSettings().subscribe((v) => got(3, () => (this.settings = v))),
			// the places and the notes, for the task picked and its editor: the calendar doesn't wait for them
			app.places.observePlaces().subscribe((v) => {
				this.places = v;
				this.compute();
			}),
			app.notes.observeNoteHeaders().subscribe((v) => {
				this.notes = v;
				this.compute();
			}),
			// the spaces another account shares with this one: there, someone else's tasks never show
			app.cloud.observeSharing().subscribe((v) => {
				this.memberOf = new Set(v.filter((x) => x.role === 'member').map((x) => x.spaceId as SpaceId));
				this.compute();
			})
		);
		const visible = () => this.compute();
		document.addEventListener('visibilitychange', visible);
		this.stops.push(() => document.removeEventListener('visibilitychange', visible));
		const onMinute = () => {
			this.minute = setTimeout(() => {
				this.compute();
				onMinute();
			}, 60_000 - (Date.now() % 60_000));
		};
		onMinute();
	}

	dispose() {
		clearTimeout(this.minute);
		this.stops.forEach((s) => s());
	}

	/** A month, or a week by the hour: kept in this browser. The day shown stays in sight. */
	setMode(mode: CalendarMode) {
		if (mode === this.mode) return;
		const { start, today } = this.uiState;
		// a month becomes today's week when today is in it, else its first week; a week becomes the month most of it is in
		if (mode === 'week') this.shown = firstOfMonth(today) === start ? null : start;
		else if (this.shown != null) this.shown = start + 3;
		this.mode = mode;
		try {
			localStorage.setItem(MODE_KEY, mode);
		} catch {
			// kept for this visit
		}
		this.compute();
	}

	/** The month or the week before ([by] -1) or after (1). */
	go(by: number) {
		const s = this.uiState.start;
		this.shown = this.mode === 'week' ? s + 7 * by : plusMonths(s, by);
		this.compute();
	}

	/** Back to today's month or week. */
	goToday() {
		this.shown = null;
		this.compute();
	}

	/** The tasks of [scope] only, as Tasks shows them. */
	show(scope: Scope) {
		if (scope.space === this.scope.space && scope.project === this.scope.project && (scope.inbox ?? false) === (this.scope.inbox ?? false)) return;
		this.scope = scope;
		this.compute();
	}

	/** Shows [id] beside the calendar, or nothing. */
	select(id: TaskId | null) {
		if (id === this.selectedId) return;
		this.selectedId = id;
		this.compute();
	}

	/**
	 * Moves [t] to [day], and to [time] when given (null: the whole day, no time); returns how to put it back, with its
	 * subtasks as they were. Nothing when it is there already.
	 */
	async move(t: Task, day: LocalDate, time?: LocalTime | null): Promise<(() => Promise<void>) | null> {
		const fresh = this.tasks.find((x) => x.id === t.id) ?? t;
		const label = time === undefined ? fresh.time : time == null ? '' : clockLabel(time);
		if (fresh.day === day && fresh.time === label) return null;
		const before = [fresh, ...descendantsOf(this.tasks, fresh.id)];
		await this.app.tasks.update({ ...fresh, day, time: label });
		return () => this.app.tasks.restore(before);
	}

	hasSubtasks(id: TaskId): boolean {
		return childrenOf(this.tasks, id).length > 0;
	}

	update(task: Task) {
		return this.app.tasks.update(task);
	}

	setParent(child: TaskId, parent: TaskId | null) {
		return this.app.tasks.setParent(child, parent);
	}

	moveToTomorrow(id: TaskId) {
		return this.app.tasks.moveToTomorrow(id);
	}

	setStarted(id: TaskId, started: boolean) {
		return this.app.tasks.setStarted(id, started);
	}

	addSubtask(parent: Task, text: string) {
		const p = new TaskParse(text, this.places.map((x) => x.name), this.app.clock.now(), this.settings.dayParts);
		return this.app.tasks.add({ ...p.toTask(parent.space), parentId: parent.id }, p.projectToken);
	}

	/** Moves a task (with its subtasks, or leaving them a level up) to the trash; returns how to put it back. */
	async delete(id: TaskId, withSubtasks: boolean): Promise<(() => Promise<void>) | null> {
		const entry = withSubtasks ? await this.app.tasks.deleteTree(id) : await this.app.tasks.deleteKeepingSubtasks(id);
		return entry == null ? null : async () => void (await this.app.trash.restore(entry));
	}

	/** Ticks a task alone, or unticks it; returns the way back of a tick, with what was below it. */
	async toggle(id: TaskId): Promise<(() => Promise<void>) | null> {
		const t = this.tasks.find((x) => x.id === id);
		if (!t) return null;
		const before = [t, ...descendantsOf(this.tasks, id)];
		await this.app.tasks.toggle(id);
		if (!t.done) celebrateDone(t.prio);
		return t.done ? null : () => this.app.tasks.restore(before);
	}

	private compute() {
		if (this.seen !== 0b1111) return;
		const now = this.app.clock.now();
		const today = dayOfMoment(now);
		const at = this.shown ?? today;
		const week = this.mode === 'week';
		const start = week ? mondayOf(at) : firstOfMonth(at);
		const end = week ? start + 6 : plusMonths(start, 1) - 1;
		const weeks: LocalDate[] = [];
		for (let m = mondayOf(start); m <= end; m += 7) weeks.push(m);
		const showWhereOwner = this.settings.othersTasks;
		if (this.others.showWhereOwner !== showWhereOwner || this.others.memberOf !== this.memberOf) this.others = { showWhereOwner, memberOf: this.memberOf };
		const others = this.others;
		const { space, project, inbox } = this.scope;
		const mine = this.tasks.filter(
			(t) =>
				!hidesTask(others, t) &&
				(space == null || t.space === space) &&
				(project == null || t.projectId === project) &&
				(!inbox || t.projectId == null)
		);
		const entries = calendarEntries(mine, weeks[0], weeks[weeks.length - 1] + 6);
		let open = 0;
		for (const [d, es] of entries) if (d >= start && d <= end) for (const e of es) if (e.kind !== 'deadline' && !e.task.done) open++;
		this.uiState = {
			loaded: true,
			today,
			now,
			mode: this.mode,
			start,
			weeks,
			entries,
			open,
			spaces: new Map(this.spaces.map((s) => [s.id, s])),
			projectNames: new Map(this.projects.map((p) => [p.id, p.name])),
			selected: this.detail(),
			settings: this.settings,
			all: { tasks: this.tasks, spaces: this.spaces, projects: this.projects, places: this.places, notes: this.notes }
		};
	}

	/** The task picked, with what its detail shows: none once it has gone (deleted, or someone else's). */
	private detail(): TaskDetailState | null {
		const t = this.selectedId ? this.tasks.find((x) => x.id === this.selectedId) : undefined;
		const space = t ? this.spaces.find((x) => x.id === t.space) : undefined;
		if (!t || !space || hidesTask(this.others, t)) return null;
		return {
			task: t,
			space,
			project: this.projects.find((p) => p.id === t.projectId) ?? null,
			parent: t.parentId ? (this.tasks.find((x) => x.id === t.parentId) ?? null) : null,
			subtasks: childrenOf(this.tasks, t.id),
			note: t.noteId ? (this.notes.find((n) => n.id === t.noteId) ?? null) : null
		};
	}
}
