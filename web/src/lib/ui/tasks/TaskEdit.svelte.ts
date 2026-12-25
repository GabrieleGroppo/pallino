import type { AppContainer } from '$lib/app/AppContainer';
import { first } from '$lib/data/Flow';
import type { TaskId } from '$lib/data/ids';
import { MAX_PROJECTS } from '$lib/data/projects/Project';
import { ME, type Task } from '$lib/data/tasks/Task';
import { mentionOf, personFor } from '$lib/logic/pool/people';
import { PoolLine, tagKey } from '$lib/logic/pool/PoolLine';
import { changed, lineOf } from '$lib/logic/pool/taskLine';
import { plannedOn } from '$lib/logic/tasks/tasks';
import type { LocalDate } from '$lib/logic/time';
import type { ShellViewModel } from '$lib/ui/shell/ShellViewModel.svelte';

/** A task being changed: as the line it could have been written in, and field by field. Each change is saved as it is made. */
export class TaskEdit {
	text = $state('');
	private before = $state.raw<PoolLine>(new PoolLine('', 0));
	line = $derived.by(() => this.read(this.text));
	/** One change at a time: each starts from what the one before left. */
	private last: Promise<void> = Promise.resolve();

	constructor(
		private readonly app: AppContainer,
		private readonly vm: ShellViewModel,
		private readonly toast: (message: string) => void,
		private readonly id: TaskId
	) {}

	private read(text: string) {
		return new PoolLine(text, this.vm.now, this.vm.settings.dayParts);
	}

	/** Starts from [t] as it is, unless something is being written. */
	show(t: Task) {
		if (this.text !== this.before.text) return;
		this.restart(t);
	}

	private restart(t: Task) {
		const { pool, today } = this.vm;
		const people = (pool.space(t.space)?.people ?? []).map((p) => p.name);
		const text = lineOf(t, pool.nameOf(t), t.who === '' || t.who === ME ? null : mentionOf(t.who, people), today);
		this.before = this.read(text);
		this.text = text;
	}

	private change(how: (t: Task) => Task | Promise<Task>): Promise<void> {
		return (this.last = this.last.then(async () => {
			const t = await this.now();
			if (!t) return;
			const next = await how(t);
			if (JSON.stringify(next) !== JSON.stringify(t)) await this.app.tasks.update(next);
		}));
	}

	private async now(): Promise<Task | null> {
		return (await first(this.app.tasks.observeTasks())).find((t) => t.id === this.id) ?? null;
	}

	/** What the line says differently goes to the task; the rest of the task stays as it is. */
	keepLine(): Promise<void> {
		const { before } = this;
		const after = this.read(this.text);
		if (after.text === before.text) return this.last;
		// a line without a title says nothing of the task
		if (after.title === '') {
			this.text = before.text;
			return this.last;
		}
		this.before = after;
		return this.change(async (t) => {
			let next = changed(t, before, after);
			const key = (l: PoolLine) => (l.name == null ? null : tagKey(l.name));
			if (key(after) !== key(before)) {
				const project = after.name == null ? null : await this.app.projects.ensure(t.space, after.name);
				if (after.name != null && !project) this.toast(`This space has ${MAX_PROJECTS} projects already`);
				else next = { ...next, projectId: project?.id ?? null };
			}
			if (after.who !== before.who) {
				const space = this.vm.pool.space(t.space);
				next = { ...next, who: (space && after.who ? personFor(space, this.vm.settings.firstName, after.who) : '') || ME };
			}
			return next;
		});
	}

	/** Changes what is said of the task apart from its line, which is saved before. */
	put(patch: Partial<Task>): Promise<void> {
		void this.keepLine();
		return this.change((t) => ({ ...t, ...patch }));
	}

	plan(day: LocalDate | null): Promise<void> {
		void this.keepLine();
		return this.change((t) => plannedOn(t, day, this.vm.today));
	}
}
