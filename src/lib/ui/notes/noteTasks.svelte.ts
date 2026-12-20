import { getContext, setContext } from 'svelte';
import type { AppContainer } from '$lib/app/AppContainer';
import type { TaskId } from '$lib/data/ids';
import type { Task } from '$lib/data/tasks/Task';

/*
 * The tasks the blocks of a note draw (NoteTaskBlock): every task by its id, as they change, for the note's page. A
 * task in a note can be any task, attached to this note or to another: the same task can be in several notes.
 */

/** What a task's block asks for: the task, a tick, to be opened, and its menu. */
export interface NoteTaskActions {
	/** The task of [id], or undefined when it isn't here (deleted, or not come yet from Pallino Cloud). */
	task(id: TaskId): Task | undefined;
	today(): number;
	toggle(id: TaskId): void;
	/** Goes to the task itself. */
	open(id: TaskId): void;
	/** Its menu, at [x], [y] (a right click, or a long press on a phone); [kept] the title its line keeps. */
	menu(id: TaskId, kept: string, x: number, y: number): void;
}

export class NoteTaskLookup {
	byId = $state.raw(new Map<TaskId, Task>());
	private readonly stop: () => void;

	constructor(app: AppContainer) {
		this.stop = app.tasks.observeTasks().subscribe((tasks) => (this.byId = new Map(tasks.map((t) => [t.id, t]))));
	}

	destroy() {
		this.stop();
	}
}

const KEY = Symbol('pallino.noteTasks');

/** The tasks a note's page gives the blocks of its preview. */
export function provideNoteTasks(actions: NoteTaskActions) {
	setContext(KEY, actions);
}

/** The tasks of the note's page; none in a preview of its own (a note's row), where a block reads as its to-do. */
export function noteTasksHere(): NoteTaskActions | undefined {
	return getContext<NoteTaskActions | undefined>(KEY);
}
