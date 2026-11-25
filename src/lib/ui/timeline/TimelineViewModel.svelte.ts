import type { AppContainer } from '$lib/app/AppContainer';
import type { ProjectId, SpaceId, TaskId } from '$lib/data/ids';
import type { Project } from '$lib/data/projects/Project';
import type { Space } from '$lib/data/spaces/Space';
import type { Task } from '$lib/data/tasks/Task';
import { descendantsOf } from '$lib/logic/tasks/tasks';
import { dayOfMoment, type LocalDate, type LocalDateTime } from '$lib/logic/time';
import { planDay, type DayPlan } from '$lib/logic/timeline/dayPlan';

/** How many days the strip at the top offers, today first. */
export const TIMELINE_DAYS = 7;

export interface TimelineUiState {
	loaded: boolean;
	today: LocalDate;
	/** The time it is, to the minute: where Now goes, and which task is going on. */
	now: LocalDateTime;
	/** The day shown and its plan, every space together. */
	plan: DayPlan;
	/** Today and the days after it, to pick one, and how many open tasks each has. */
	days: { day: LocalDate; open: number }[];
	spaces: Map<SpaceId, Space>;
	projectNames: Map<ProjectId, string>;
	/** The title of each task's parent, for a subtask on its own in the plan. */
	parentTitles: Map<TaskId, string>;
}

/** Timeline: what there is to do on a day, every space together, from the top of the day down (ui/timeline/TimelineViewModel.kt). */
export class TimelineViewModel {
	uiState = $state.raw<TimelineUiState>(undefined as never);

	private tasks: Task[] = [];
	private spaces: Space[] = [];
	private projects: Project[] = [];
	private seen = 0;
	/** The day picked; null follows today, also once it becomes tomorrow. */
	private picked: LocalDate | null = null;
	private minute: ReturnType<typeof setTimeout> | undefined;
	private readonly stops: (() => void)[] = [];

	constructor(private readonly app: AppContainer) {
		const now = app.clock.now();
		const today = dayOfMoment(now);
		this.uiState = { loaded: false, today, now, plan: planDay([], today, now), days: [], spaces: new Map(), projectNames: new Map(), parentTitles: new Map() };
		const got = (bit: number, assign: () => void) => {
			assign();
			this.seen |= 1 << bit;
			this.compute();
		};
		this.stops.push(
			app.tasks.observeTasks().subscribe((v) => got(0, () => (this.tasks = v))),
			app.spaces.observeSpaces().subscribe((v) => got(1, () => (this.spaces = v))),
			app.projects.observeProjects().subscribe((v) => got(2, () => (this.projects = v)))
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

	/** Shows [day]'s plan (today's again with today). */
	pick(day: LocalDate) {
		this.picked = day === this.uiState.today ? null : day;
		this.compute();
	}

	/** Ticks a task alone, or unticks it; returns the way back of a tick, with what was below it. */
	async toggle(id: TaskId): Promise<(() => Promise<void>) | null> {
		const t = this.tasks.find((x) => x.id === id);
		if (!t) return null;
		const before = [t, ...descendantsOf(this.tasks, id)];
		await this.app.tasks.toggle(id);
		return t.done ? null : () => this.app.tasks.restore(before);
	}

	private compute() {
		if (this.seen !== 0b111) return;
		const now = this.app.clock.now();
		const today = dayOfMoment(now);
		// a day picked that has passed: today
		const shown = this.picked != null && this.picked >= today ? this.picked : today;
		const plan = planDay(this.tasks, shown, now);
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
			days: Array.from({ length: TIMELINE_DAYS }, (_, i) => today + i).map((day) => ({ day, open: day === shown ? plan.open : planDay(this.tasks, day, now).open })),
			spaces: new Map(this.spaces.map((s) => [s.id, s])),
			projectNames: new Map(this.projects.map((p) => [p.id, p.name])),
			parentTitles
		};
	}
}
