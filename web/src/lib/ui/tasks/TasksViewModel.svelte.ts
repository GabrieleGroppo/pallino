import type { AppContainer } from '$lib/app/AppContainer';
import type { TaskId } from '$lib/data/ids';
import { SAVED_TASK_FILTERS, savedTaskFilters } from '$lib/data/settings/SavedFilters';
import type { Task } from '$lib/data/tasks/Task';
import { EVERYWHERE, samePlace, type Pool } from '$lib/logic/pool/Pool';
import { groupingsIn, isDone, readGrouping, sectionsIn, statsIn, type PoolSection, type TaskGrouping } from '$lib/logic/pool/sections';
import { NO_TASK_FILTERS, anyTaskFilter, taskMatches, type TaskFilters } from '$lib/logic/tasks/TaskFilters';
import { phone } from '$lib/ui/phone.svelte';
import type { ShellViewModel } from '$lib/ui/shell/ShellViewModel.svelte';
import { taskBoard, type BoardColumn, type BoardGroup } from './taskBoard';
import { taskView } from './taskView.svelte';

/** The row of the settings the list's grouping is in, as Android keeps it. */
const GROUPING = 'taskGrouping';

/** A line of the list: a section's title, a task, or the picture of a page with nothing to do. */
export type TaskLine = { kind: 'nothing'; key: string } | { kind: 'title'; key: string; section: PoolSection } | { kind: 'task'; key: string; task: Task; section: PoolSection };

/** Tasks: what is in the place shown and passes the filters, as a list in sections or as a board. One for the app's life. */
export class TasksViewModel {
	/** They last as long as the page is open: a list found narrowed the day after would seem to have lost its tasks. */
	filters = $state.raw<TaskFilters>(NO_TASK_FILTERS);
	/** What is done is folded until it is asked for. */
	doneShown = $state(false);

	filtering = $derived(anyTaskFilter(this.filters));
	kept = $derived.by(() => savedTaskFilters.read(this.shell.values[SAVED_TASK_FILTERS]));
	board = $derived(!phone.current && taskView.current === 'board');
	groupings: TaskGrouping[] = $derived.by(() => groupingsIn(this.shell.pool, this.shell.place));
	private chosen: TaskGrouping = $derived.by(() => readGrouping(this.shell.values[GROUPING]));
	/** The one chosen, where it can be. */
	grouping: TaskGrouping = $derived(this.groupings.includes(this.chosen) ? this.chosen : 'day');
	boardGroup: BoardGroup = $derived(taskView.group === 'status' || this.groupings.includes(taskView.group) ? taskView.group : 'status');

	/** The tasks that pass. */
	private pool: Pool = $derived.by(() => {
		const { pool, today, now } = this.shell;
		const { filters } = this;
		return this.filtering ? pool.only((t) => taskMatches(filters, t, today, now)) : pool;
	});
	here = $derived.by(() => (this.filtering || !samePlace(this.shell.place, EVERYWHERE) ? statsIn(this.pool, this.shell.today, this.shell.place) : this.shell.stats));
	private sections: PoolSection[] = $derived.by(() => sectionsIn(this.pool, this.shell.place, this.grouping, this.shell.today));
	lines: TaskLine[] = $derived.by(() => {
		const lines: TaskLine[] = [];
		// what is done stays under it; what the filters hide is said in words
		if (this.sections.every(isDone) && !(this.filtering && this.sections.length === 0)) lines.push({ kind: 'nothing', key: 'nothing' });
		for (const section of this.sections) {
			lines.push({ kind: 'title', key: section.key, section });
			if (isDone(section) && !this.doneShown) continue;
			for (const task of section.tasks) lines.push({ kind: 'task', key: task.id, task, section });
		}
		return lines;
	});
	columns: BoardColumn[] = $derived.by(() => taskBoard({ group: this.boardGroup, pool: this.pool, place: this.shell.place, today: this.shell.today, now: this.shell.now }));

	constructor(
		private readonly app: AppContainer,
		private readonly shell: ShellViewModel
	) {}

	passes(t: Task): boolean {
		return taskMatches(this.filters, t, this.shell.today, this.shell.now);
	}

	groupBy(g: TaskGrouping) {
		void this.app.settings.setValues({ [GROUPING]: g });
	}

	private get keptRow() {
		return this.shell.values[SAVED_TASK_FILTERS];
	}

	private saveKept(row: string) {
		void this.app.settings.setValues({ [SAVED_TASK_FILTERS]: row });
	}

	keep(name: string) {
		this.saveKept(savedTaskFilters.keep(this.keptRow, name, this.filters));
	}

	renameKept(id: string, name: string) {
		this.saveKept(savedTaskFilters.rename(this.keptRow, id, name));
	}

	/** Drops the one kept as [id]; returns how to have it back. */
	dropKept(id: string): () => void {
		const row = this.keptRow ?? '';
		this.saveKept(savedTaskFilters.without(row, id));
		return () => this.saveKept(row);
	}

	/** Where [id] is in the list, or -1. */
	indexOf(id: TaskId): number {
		return this.lines.findIndex((l) => l.key === id);
	}
}
