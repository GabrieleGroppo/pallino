import { getContext, setContext } from 'svelte';
import type { AppContainer } from '$lib/app/AppContainer';
import type { AddViewModel } from './add/AddViewModel.svelte';
import type { NotesViewModel } from './notes/NotesViewModel.svelte';
import type { SearchViewModel } from './search/SearchViewModel.svelte';
import type { ShellViewModel } from './shell/ShellViewModel.svelte';
import type { TaskActions } from './tasks/TaskActions.svelte';
import type { TasksViewModel } from './tasks/TasksViewModel.svelte';

/** What every screen gets from the frame: the repositories, what is shown, and the frame's own actions. */
export interface Shell {
	app: AppContainer;
	vm: ShellViewModel;
	/** What is being added, and what is looked for. */
	add: AddViewModel;
	search: SearchViewModel;
	/** What can be done to a task, wherever it is. */
	tasks: TaskActions;
	/** The models of the two lists: each one for the app's life, made the first time it is shown. */
	tasksList(): TasksViewModel;
	notesList(): NotesViewModel;
	/** Opens Add for what the page is of, a task starting from [words] ("tomorrow"); on a phone, a new note is its page. */
	openAdd(words?: string): void;
	openSearch(): void;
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
