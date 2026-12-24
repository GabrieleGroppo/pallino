import type { AppContainer } from '$lib/app/AppContainer';
import type { Task } from '$lib/data/tasks/Task';
import { childrenOf, descendantsOf } from '$lib/logic/tasks/tasks';
import { celebrateDone } from '$lib/ui/components/celebrate';
import type { ShellViewModel } from '$lib/ui/shell/ShellViewModel.svelte';

export interface Question {
	title: string;
	message: string;
	choices: { label: string; danger?: boolean; action: () => void }[];
}

type Toast = (message: string, undo?: () => void | Promise<void>) => void;

/** What can be done to a task wherever it is shown (a list, the board, a note): with what has to be asked first, and Undo. */
export class TaskActions {
	/** What is asked before it is done; the frame shows it. */
	asked = $state.raw<Question | null>(null);

	constructor(
		private readonly app: AppContainer,
		private readonly vm: ShellViewModel,
		private readonly toast: Toast
	) {}

	private get all() {
		return this.vm.pool.tasks;
	}

	/** [t] as it is now: another device may have changed it since it was drawn. */
	fresh(t: Task): Task {
		return this.vm.pool.task(t.id) ?? t;
	}

	/** Ticks or unticks [t]; with subtasks still to do it is asked whether they are done too. */
	async toggle(t: Task): Promise<void> {
		const now = this.fresh(t);
		if (now.done || !descendantsOf(this.all, now.id).some((d) => !d.done)) return this.tick(now, false);
		this.asked = {
			title: 'Complete its subtasks too?',
			message: `“${now.title}” has subtasks still open.`,
			choices: [
				{ label: 'Complete all', action: () => void this.tick(now, true) },
				{ label: 'Only this one', action: () => void this.tick(now, false) }
			]
		};
	}

	private async tick(t: Task, tree: boolean) {
		const before = [t, ...descendantsOf(this.all, t.id)];
		if (tree) await this.app.tasks.completeTree(t.id);
		else await this.app.tasks.toggle(t.id);
		if (t.done) return;
		celebrateDone(t.prio);
		this.toast(t.recurrence ? `“${t.title}” moved to its next date` : `Completed “${t.title}”`, () => this.app.tasks.restore(before));
	}

	update(t: Task) {
		return this.app.tasks.update(t);
	}

	/** Saves [moved], [t] put somewhere else on the board, and says so. */
	async move(t: Task, moved: Task, where: string) {
		const before = [t, ...descendantsOf(this.all, t.id)];
		await this.app.tasks.update(moved);
		this.toast(`Moved “${t.title}” to ${where}`, () => this.app.tasks.restore(before));
	}

	/** Puts [t] in the trash, asking about its subtasks. [onGone]: once it is chosen. */
	remove(t: Task, onGone: () => void = () => {}) {
		const run = async (tree: boolean) => {
			onGone();
			const entry = tree ? await this.app.tasks.deleteTree(t.id) : await this.app.tasks.deleteKeepingSubtasks(t.id);
			if (entry != null) this.toast(`Deleted “${t.title}”`, async () => void (await this.app.trash.restore(entry)));
		};
		if (childrenOf(this.all, t.id).length === 0) return void run(false);
		this.asked = {
			title: 'Delete its subtasks too?',
			message: `“${t.title}” has subtasks.`,
			choices: [
				{ label: 'Delete all', danger: true, action: () => void run(true) },
				{ label: 'Keep the subtasks', action: () => void run(false) }
			]
		};
	}

	async tomorrow(t: Task) {
		const before = [this.fresh(t)];
		await this.app.tasks.moveToTomorrow(t.id);
		this.toast(`“${t.title}” moved to tomorrow`, () => this.app.tasks.restore(before));
	}
}
