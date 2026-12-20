import { CALENDAR_ENABLED, PHONE_TASK_VIEWS_ENABLED } from '$lib/ui/navigation';
import { phone } from '$lib/ui/phone.svelte';

/**
 * How Tasks shows its tasks: a list, a board of columns, and a third view: on a phone the day's timeline
 * (TimelineScreen), on a computer a calendar (CalendarScreen; the timeline isn't on a computer for now). Kept on this
 * computer, as the side or the centre of the task panel; `?view=` in an address (from /timeline, `G D`, Timeline's
 * "Show in the list") chooses it, and keeps it. The timeline and the calendar stand for each other where only one is.
 */
export type TaskView = 'list' | 'board' | 'timeline' | 'calendar';

const ALL_VIEWS: { value: TaskView; label: string; icon: string }[] = [
	{ value: 'list', label: 'List', icon: 'tasks' },
	{ value: 'board', label: 'Board', icon: 'board' },
	{ value: 'timeline', label: 'Timeline', icon: 'timeline' },
	{ value: 'calendar', label: 'Calendar', icon: 'calendar' }
];

/**
 * The views of this screen: a phone has the timeline, a computer the calendar (each while it is on); a phone with its
 * other views off has the list alone.
 */
export function taskViews(): { value: TaskView; label: string; icon: string }[] {
	if (phone.current) return ALL_VIEWS.filter((v) => v.value === 'list' || (PHONE_TASK_VIEWS_ENABLED && v.value !== 'calendar'));
	return ALL_VIEWS.filter((v) => v.value !== 'timeline' && (CALENDAR_ENABLED || v.value !== 'calendar'));
}

/**
 * The view shown for [v] on this screen: the timeline on a computer is the calendar (or the list while it is off), the
 * calendar on a phone the timeline; a phone with its other views off shows the list.
 */
export function shownView(v: TaskView): TaskView {
	if (phone.current) return !PHONE_TASK_VIEWS_ENABLED ? 'list' : v === 'calendar' ? 'timeline' : v;
	if (v === 'timeline' || v === 'calendar') return CALENDAR_ENABLED ? 'calendar' : 'list';
	return v;
}

const KEY = 'pallino.taskView';

export function taskViewOf(v: string | null | undefined): TaskView | null {
	return v === 'list' || v === 'board' || v === 'timeline' || v === 'calendar' ? v : null;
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

/** The view after [v], as V goes through those of this screen. */
export function nextTaskView(v: TaskView): TaskView {
	const views = taskViews();
	const i = views.findIndex((x) => x.value === shownView(v));
	return views[(i + 1) % views.length].value;
}

/** [href] (of Tasks) shown as a list: where a task of the timeline is opened whole. */
export function inList(href: string): string {
	return `${href}${href.includes('?') ? '&' : '?'}view=list`;
}
