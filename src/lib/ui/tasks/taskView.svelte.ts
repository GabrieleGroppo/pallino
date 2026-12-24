import { TASK_GROUPINGS } from '$lib/logic/pool/sections';
import type { BoardGroup } from './taskBoard';

/** How Tasks shows its tasks on a wide window; a phone has the list alone. Kept in this browser, as what the columns are. */
export type TaskView = 'list' | 'board';

const VIEW = 'pallino.taskView';
const GROUP = 'pallino.taskBoard';

function read(key: string): string | null {
	try {
		return localStorage.getItem(key);
	} catch {
		return null;
	}
}

function keep(key: string, value: string) {
	try {
		localStorage.setItem(key, value);
	} catch {
		// kept for this visit
	}
}

const groupOf = (v: string | null): BoardGroup => TASK_GROUPINGS.find((g) => g === v) ?? 'status';

class TaskViewState {
	current = $state<TaskView>(read(VIEW) === 'board' ? 'board' : 'list');
	/** What the board's columns are. */
	group = $state<BoardGroup>(groupOf(read(GROUP)));

	show(v: TaskView) {
		this.current = v;
		keep(VIEW, v);
	}

	groupBy(g: BoardGroup) {
		this.group = g;
		keep(GROUP, g);
	}
}

export const taskView = new TaskViewState();
