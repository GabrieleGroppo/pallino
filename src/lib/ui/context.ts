import { getContext, setContext } from 'svelte';
import type { AppContainer } from '$lib/app/AppContainer';
import type { NotesViewModel } from './notes/NotesViewModel.svelte';
import type { ShellViewModel } from './shell/ShellViewModel.svelte';

/** What every screen gets from the frame: the repositories, and the frame's own actions. */
export interface Shell {
	app: AppContainer;
	vm: ShellViewModel;
	/** The model of Notes, Lists and Bookmarks: one for the app's life, made the first time a list is shown. */
	notesList(): NotesViewModel;
	openAdd(mode?: 'task' | 'note' | 'list' | 'bookmark'): void;
	openSearch(text?: string): void;
	toast(message: string, undo?: () => void | Promise<void>): void;
	/** Opens the sidebar on a narrow window. */
	toggleMenu(): void;
}

const KEY = Symbol('pallino.shell');

export function provideShell(shell: Shell) {
	setContext(KEY, shell);
}

export function shell(): Shell {
	return getContext<Shell>(KEY);
}
