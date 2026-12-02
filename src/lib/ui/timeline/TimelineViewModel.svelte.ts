import type { AppContainer } from '$lib/app/AppContainer';
import { celebrate, ROCKETS_UP_TO } from '$lib/ui/components/confetti';
import type { ProjectId, SpaceId, TaskId } from '$lib/data/ids';
import type { Project } from '$lib/data/projects/Project';
import type { Space } from '$lib/data/spaces/Space';
import type { Task } from '$lib/data/tasks/Task';
import { hidesTask, NO_OTHERS, type OthersTasks } from '$lib/logic/tasks/othersTasks';
import { descendantsOf } from '$lib/logic/tasks/tasks';
import { dayOfMoment, type LocalDate, type LocalDateTime } from '$lib/logic/time';
import { openByDay, planDay, type DayPlan } from '$lib/logic/timeline/dayPlan';

export interface TimelineUiState {
	loaded: boolean;
	today: LocalDate;
	/** The time it is, to the minute: where Now goes, and which task is going on. */
	now: LocalDateTime;
	/** The day shown and its plan, every space together. */
	plan: DayPlan;
	/** How many open tasks each day has, for the days that have some: the dots of the days to pick from. */
	openOn: Map<LocalDate, number>;
	spaces: Map<SpaceId, Space>;
	projectNames: Map<ProjectId, string>;
	/** The title of each task's parent, for a subtask on its own in the plan. */
	parentTitles: Map<TaskId, string>;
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
	private others: OthersTasks = NO_OTHERS;
	private showWhereOwner = false;
	private memberOf = new Set<SpaceId>();
	private seen = 0;
	/** The day picked, and the day it was picked on: a new day starts on today. Null follows today. */
	private picked: { day: LocalDate; on: LocalDate } | null = null;
	private minute: ReturnType<typeof setTimeout> | undefined;
	private readonly stops: (() => void)[] = [];

	constructor(private readonly app: AppContainer) {
		const now = app.clock.now();
		const today = dayOfMoment(now);
		this.uiState = { loaded: false, today, now, plan: planDay([], today, now), openOn: new Map(), spaces: new Map(), projectNames: new Map(), parentTitles: new Map() };
		const got = (bit: number, assign: () => void) => {
			assign();
			this.seen |= 1 << bit;
			this.compute();
		};
		this.stops.push(
			app.tasks.observeTasks().subscribe((v) => got(0, () => (this.tasks = v))),
			app.spaces.observeSpaces().subscribe((v) => got(1, () => (this.spaces = v))),
			app.projects.observeProjects().subscribe((v) => got(2, () => (this.projects = v))),
			app.settings.observeSettings().subscribe((v) => got(3, () => (this.showWhereOwner = v.othersTasks))),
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

	/** Ticks a task alone, or unticks it; returns the way back of a tick, with what was below it. */
	async toggle(id: TaskId): Promise<(() => Promise<void>) | null> {
		const t = this.tasks.find((x) => x.id === id);
		if (!t) return null;
		const before = [t, ...descendantsOf(this.tasks, id)];
		await this.app.tasks.toggle(id);
		if (!t.done) celebrate(t.prio <= ROCKETS_UP_TO);
		return t.done ? null : () => this.app.tasks.restore(before);
	}

	private compute() {
		if (this.seen !== 0b1111) return;
		const now = this.app.clock.now();
		const today = dayOfMoment(now);
		// a day picked yesterday: today, now that it is another day
		const shown = this.picked != null && this.picked.on === today ? this.picked.day : today;
		if (this.others.showWhereOwner !== this.showWhereOwner || this.others.memberOf !== this.memberOf)
			this.others = { showWhereOwner: this.showWhereOwner, memberOf: this.memberOf };
		const others = this.others;
		const mine = this.tasks.filter((t) => !hidesTask(others, t));
		const plan = planDay(mine, shown, now);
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
			openOn: openByDay(mine, now),
			spaces: new Map(this.spaces.map((s) => [s.id, s])),
			projectNames: new Map(this.projects.map((p) => [p.id, p.name])),
			parentTitles
		};
	}
}
