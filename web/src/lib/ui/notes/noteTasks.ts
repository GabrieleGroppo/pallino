import type { TaskId } from '$lib/data/ids';
import type { Task } from '$lib/data/tasks/Task';
import type { LocalDate } from '$lib/logic/time';

/** What a task drawn in a note asks for (NoteTaskBlock): the task, a tick, to be opened, and its menu. */
export interface NoteTaskActions {
	/** The task of [id], or undefined when it isn't here (deleted, or not come yet from Pallino Cloud). */
	task(id: TaskId): Task | undefined;
	today(): LocalDate;
	toggle(id: TaskId): void;
	open(id: TaskId): void;
	/** Its menu, at [x], [y]; [kept] the title its line keeps. */
	menu(id: TaskId, kept: string, x: number, y: number): void;
}
