import { getContext, setContext } from 'svelte';
import type { AppContainer } from '$lib/app/AppContainer';
import type { NotesViewModel } from './notes/NotesViewModel.svelte';
import type { LineViewModel } from './pool/LineViewModel.svelte';
import type { ShellViewModel } from './shell/ShellViewModel.svelte';
import type { TaskActions } from './tasks/TaskActions.svelte';
import type { TasksViewModel } from './tasks/TasksViewModel.svelte';

/** What every screen gets from the frame: the repositories, what is shown, and the frame's own actions. */
export interface Shell {
	app: AppContainer;
	vm: ShellViewModel;
	/** The line over the lists, and the new task's surface. */
	line: LineViewModel;
	/** What can be done to a task, wherever it is. */
	tasks: TaskActions;
	/** The models of the two lists: each one for the app's life, made the first time it is shown. */
	tasksList(): TasksViewModel;
	notesList(): NotesViewModel;
	/** A new, empty note in the place shown, opened to write in; with [text], what it starts from. */
	newNote(text?: string): void;
	openNewSpace(): void;
	/** A message at the bottom, with an action ([undo], called [label], Undo unless told) when given. */
	toast(message: string, undo?: () => void | Promise<void>, label?: string): void;
}

const KEY = Symbol('pallino.shell');

export function provideShell(shell: Shell) {
	setContext(KEY, shell);
}

export function shell(): Shell {
	return getContext<Shell>(KEY);
}
