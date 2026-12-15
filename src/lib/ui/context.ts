import { getContext, setContext } from 'svelte';
import type { AppContainer } from '$lib/app/AppContainer';
import type { ProjectId, SpaceId } from '$lib/data/ids';
import type { Task } from '$lib/data/tasks/Task';
import type { Space } from '$lib/data/spaces/Space';
import type { LocalDate, LocalTime } from '$lib/logic/time';
import type { NotesViewModel } from './notes/NotesViewModel.svelte';
import type { ShellViewModel } from './shell/ShellViewModel.svelte';

/** What every screen gets from the frame: the repositories, and the frame's own actions. */
export interface Shell {
	app: AppContainer;
	vm: ShellViewModel;
	/** The model of Notes (lists and bookmarks too): one for the app's life, made the first time a list is shown. */
	notesList(): NotesViewModel;
	/**
	 * Add, in [mode]; with [when] a task on that day (at that time), as a day of the calendar clicked; with [forNote] a
	 * task for a note (its Tasks → New task), in its space and project, given to [forNote.onadded] once saved.
	 */
	openAdd(mode?: 'task' | 'note' | 'bookmark', when?: { day: LocalDate; time?: LocalTime | null } | null, forNote?: ForNote | null): void;
	openSearch(text?: string): void;
	openNewSpace(): void;
	/** A message at the bottom, with an action ([undo], called [label], Undo unless told) when given. */
	toast(message: string, undo?: () => void | Promise<void>, label?: string): void;
	/** The space of the page shown (a note's), in whose colour a phone's frame is drawn; null where the address says it. */
	tint(space: Space | null): void;
	/**
	 * The space selector of the sidebar: whether it is open (S opens it), and the space chosen in it. With null, all of
	 * them, the page may show a space or a project chosen in the sidebar's tree.
	 */
	selector: { open: boolean; space: SpaceId | null };
	/** A phone's side menu: whether it is open. */
	menu: { open: boolean };
}

/** A task written on Add for a note: in the note's [space] and [project], handed to [onadded] once it is saved. */
export interface ForNote {
	space: SpaceId;
	project: ProjectId | null;
	onadded: (task: Task) => void;
}

const KEY = Symbol('pallino.shell');

export function provideShell(shell: Shell) {
	setContext(KEY, shell);
}

export function shell(): Shell {
	return getContext<Shell>(KEY);
}
