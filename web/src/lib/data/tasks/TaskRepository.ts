import type { Flow } from '$lib/data/Flow';
import type { NoteId, SpaceId, TaskId } from '$lib/data/ids';
import type { NewTask, Task, TaskCount } from './Task';

/**
 * The tasks of every space, as the app's TaskRepository: observe…() for what a screen shows, async functions named
 * after what the user does. SQLite, rows and SQL stay behind it (data/tasks/local).
 */
export interface TaskRepository {
	/** Every task, in list order (subtasks and completed ones included); emits again after every change. */
	observeTasks(): Flow<Task[]>;
	/** How many open tasks each space has in each project (or none): what the sidebar shows, without the tasks. */
	observeTaskCounts(): Flow<TaskCount[]>;
	/** The tasks attached to note [id], as they change. */
	observeNoteTasks(id: NoteId): Flow<Task[]>;
	/**
	 * Adds a task with a new id at the top: its &project ([projectToken]) found or made in its space, its person known
	 * by name there (you, when it names nobody), its tags capped. Returns it as saved.
	 */
	add(task: NewTask, projectToken?: string | null): Promise<Task>;
	/** Saves a change to a task; its subtasks in its project follow it to a new one. */
	update(task: Task): Promise<void>;
	/** Ticks a task (a habit moves to its next date instead), or unticks it. */
	toggle(id: TaskId): Promise<void>;
	/**
	 * The tasks linked to [note] that are in space [from] go to [to] with their subtasks, out of their projects: a link
	 * holds within one space. Returns them as they were, to put back with [restore].
	 */
	moveWithNote(note: NoteId, from: SpaceId, to: SpaceId): Promise<Task[]>;
	/** Ticks a task and everything below it. */
	completeTree(id: TaskId): Promise<void>;
	/** Puts tasks back as they were before a completion, in one write. */
	restore(before: Task[]): Promise<void>;
	/** Starts a task by hand, or with false puts it back to do. */
	setStarted(id: TaskId, started: boolean): Promise<void>;
	/** Moves a task to tomorrow: the day after its own, or after today when it was overdue or had no date. */
	moveToTomorrow(id: TaskId): Promise<void>;
	/** Puts [child] under [parent], or makes it top-level with null; false when that would break the two levels. */
	setParent(child: TaskId, parent: TaskId | null): Promise<boolean>;
	/** Attaches a task to a note, or detaches it with null. */
	attachToNote(task: TaskId, note: NoteId | null): Promise<void>;
	/** Moves a task and all its subtasks to the trash; returns the trash entry. */
	deleteTree(id: TaskId): Promise<number | null>;
	/** Moves a task to the trash, its subtasks up one level. */
	deleteKeepingSubtasks(id: TaskId): Promise<number | null>;
}
