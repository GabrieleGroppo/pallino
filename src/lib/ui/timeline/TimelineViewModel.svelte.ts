import type { AppContainer } from '$lib/app/AppContainer';
import { celebrateDone } from '$lib/ui/components/celebrate';
import type { ProjectId, SpaceId, TaskId } from '$lib/data/ids';
import type { NoteHeader } from '$lib/data/notes/Note';
import type { Place } from '$lib/data/places/Place';
import type { Project } from '$lib/data/projects/Project';
import { DEFAULT_SETTINGS, type AppSettings } from '$lib/data/settings/AppSettings';
import type { Space } from '$lib/data/spaces/Space';
import type { Task } from '$lib/data/tasks/Task';
import { hidesTask, NO_OTHERS, type OthersTasks } from '$lib/logic/tasks/othersTasks';
import { childrenOf, descendantsOf } from '$lib/logic/tasks/tasks';
import { ALL, type Scope } from '$lib/ui/navigation';
import type { TaskDetailState } from '$lib/ui/tasks/TasksViewModel.svelte';
import { dayOfMoment, type LocalDate, type LocalDateTime } from '$lib/logic/time';
import { openByDay, planDay, type DayPlan } from '$lib/logic/timeline/dayPlan';

export interface TimelineUiState {
	loaded: boolean;
	today: LocalDate;
	/** The time it is, to the minute: where Now goes, and which task is going on. */
	now: LocalDateTime;
	/** The day shown and its plan: of the space or project chosen, the timed tasks of the others there for their time. */
	plan: DayPlan;
	/** The eye is on: the day of every space, whatever is chosen. */
	showingAll: boolean;
	/** How many open tasks each day has, for the days that have some: the dots of the days to pick from. */
	openOn: Map<LocalDate, number>;
	spaces: Map<SpaceId, Space>;
	projectNames: Map<ProjectId, string>;
	/** The projects' icons' keys, by id. */
	projectIcons: Map<ProjectId, string>;
	/** The title of each task's parent, for a subtask on its own in the plan. */
	parentTitles: Map<TaskId, string>;
	/** The task picked on a wide window, shown beside the day (TaskDetail), or null. */
	selected: TaskDetailState | null;
	/** The reminder every task with a time has, minutes before it (the profile's). */
	reminderLead: number | null;
	/** What the editor of the task picked chooses from. */
	all: { tasks: Task[]; spaces: Space[]; projects: Project[]; places: Place[]; notes: NoteHeader[] };
}

/**
 * Timeline: what there is to do on a day, every space together, from the top of the day down (ui/timeline/TimelineViewModel.kt).
 * Someone else's tasks are theirs: neither in the plan nor taking time on the line ([OthersTasks]).
 */
export class TimelineViewModel {
	uiState = $state.raw<TimelineUiState>(undefined as never);

	private tasks: Task[] = [];
	private spaces: Space[] = [];
	private projects: Project[] = [];
	private places: Place[] = [];
	private notes: NoteHeader[] = [];
	private others: OthersTasks = NO_OTHERS;
	private settings: AppSettings = DEFAULT_SETTINGS;
	private selectedId: TaskId | null = null;
	/** Every space, or the space or project picked in Tasks. */
	private scope: Scope = ALL;
	private memberOf = new Set<SpaceId>();
	/** A scope has come from the page: the next one is a choice. */
	private scoped = false;
	private seen = 0;
	/** The day picked, and the day it was picked on: a new day starts on today. Null follows today. */
	private picked: { day: LocalDate; on: LocalDate } | null = null;
	private minute: ReturnType<typeof setTimeout> | undefined;
	private readonly stops: (() => void)[] = [];

	constructor(private readonly app: AppContainer) {
		const now = app.clock.now();
		const today = dayOfMoment(now);
		this.uiState = {
			loaded: false,
			today,
			now,
			plan: planDay([], today, now),
			showingAll: false,
			openOn: new Map(),
			spaces: new Map(),
			projectNames: new Map(),
			projectIcons: new Map(),
			parentTitles: new Map(),
			selected: null,
			reminderLead: null,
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
			// the places and the notes, for the task picked and its editor: the day doesn't wait for them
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

	/** Shows [day]'s plan, a day gone by too (today's again with today). */
	pick(day: LocalDate) {
		const today = this.uiState.today;
		this.picked = day === today ? null : { day, on: today };
		this.compute();
	}

	/**
	 * The tasks of [scope], as Tasks shows them; the timed tasks of the others stay on the line, faint. Another space
	 * or project chosen while Timeline is shown turns its eye off, as on the phone.
	 */
	show(scope: Scope) {
		if (scope.space === this.scope.space && scope.project === this.scope.project && (scope.inbox ?? false) === (this.scope.inbox ?? false)) return;
		const first = !this.scoped;
		this.scope = scope;
		this.scoped = true;
		if (!first && this.settings.timelineShowAll) void this.setShowAll(false);
		this.compute();
	}

	/** The eye: every space's day ([all]), or the space or project chosen; kept, as the phone keeps it. */
	setShowAll(all: boolean) {
		return this.app.settings.update((s) => ({ ...s, timelineShowAll: all }));
	}

	/** Shows [id] beside the day, or nothing. */
	select(id: TaskId | null) {
		if (id === this.selectedId) return;
		this.selectedId = id;
		this.compute();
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
		// a day picked yesterday: today, now that it is another day
		const shown = this.picked != null && this.picked.on === today ? this.picked.day : today;
		const showWhereOwner = this.settings.othersTasks;
		if (this.others.showWhereOwner !== showWhereOwner || this.others.memberOf !== this.memberOf) this.others = { showWhereOwner, memberOf: this.memberOf };
		const others = this.others;
		const showingAll = this.settings.timelineShowAll;
		const { space, project, inbox } = showingAll ? ALL : this.scope;
		const mine = this.tasks.filter((t) => !hidesTask(others, t));
		// a space's Inbox has its tasks in no project
		const inPlan = (t: Task) => (space == null || t.space === space) && (project == null || t.projectId === project) && (!inbox || t.projectId == null);
		const plan = planDay(mine, shown, now, inPlan);
		const titles = new Map(this.tasks.map((t) => [t.id, t.title]));
		const parentTitles = new Map<TaskId, string>();
		for (const t of [...plan.anytime, ...plan.blocks.map((b) => b.task)]) {
			const title = t.parentId ? titles.get(t.parentId) : undefined;
			if (title) parentTitles.set(t.id, title);
		}
		this.uiState = {
			loaded: true,
			today,
			now,
			plan,
			showingAll,
			openOn: openByDay(mine, now, inPlan),
			spaces: new Map(this.spaces.map((s) => [s.id, s])),
			projectNames: new Map(this.projects.map((p) => [p.id, p.name])),
			projectIcons: new Map(this.projects.map((p) => [p.id, p.icon])),
			parentTitles,
			selected: this.detail(),
			reminderLead: this.settings.reminderLead,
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
