import { getContext, setContext } from 'svelte';
import type { AppContainer } from '$lib/app/AppContainer';
import type { ShellViewModel } from './shell/ShellViewModel.svelte';

/** What every screen gets from the frame: the repositories, and the frame's own actions. */
export interface Shell {
	app: AppContainer;
	vm: ShellViewModel;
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
