/**
 * How Tasks shows its tasks: a list, a board of columns, or the day's timeline (TimelineScreen). Kept on this computer,
 * as the side or the centre of the task panel; `?view=` in an address (from /timeline, `G D`, Timeline's "Show in the
 * list") chooses it, and keeps it.
 */
export type TaskView = 'list' | 'board' | 'timeline';

export const TASK_VIEWS: { value: TaskView; label: string; icon: string }[] = [
	{ value: 'list', label: 'List', icon: 'tasks' },
	{ value: 'board', label: 'Board', icon: 'board' },
	{ value: 'timeline', label: 'Timeline', icon: 'timeline' }
];

const KEY = 'pallino.taskView';

export function taskViewOf(v: string | null | undefined): TaskView | null {
	return v === 'list' || v === 'board' || v === 'timeline' ? v : null;
}

function read(): TaskView {
	try {
		return taskViewOf(localStorage.getItem(KEY)) ?? 'list';
	} catch {
		return 'list';
	}
}

class TaskViewState {
	current = $state<TaskView>(typeof localStorage === 'undefined' ? 'list' : read());
}

/** The view Tasks shows now. */
export const taskView = new TaskViewState();

export function setTaskView(v: TaskView): void {
	taskView.current = v;
	try {
		localStorage.setItem(KEY, v);
	} catch {
		// kept for this visit
	}
}

/** The view after [v], as V goes through them. */
export function nextTaskView(v: TaskView): TaskView {
	const i = TASK_VIEWS.findIndex((x) => x.value === v);
	return TASK_VIEWS[(i + 1) % TASK_VIEWS.length].value;
}

/** The items of a phone's ⋯ for the views it doesn't show. */
export function otherViews(v: TaskView): { label: string; icon: string; onclick: () => void }[] {
	return TASK_VIEWS.filter((x) => x.value !== v).map((x) => ({ label: `Show as ${x.value === 'list' ? 'a list' : x.value === 'board' ? 'a board' : 'a timeline'}`, icon: x.icon, onclick: () => setTaskView(x.value) }));
}

/** [href] (of Tasks) shown as a list: where a task of the timeline is opened whole. */
export function inList(href: string): string {
	return `${href}${href.includes('?') ? '&' : '?'}view=list`;
}
