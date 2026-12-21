import { onDestroy, untrack } from 'svelte';
import type { NoteId, TaskId } from '$lib/data/ids';
import type { NoteHeader } from '$lib/data/notes/Note';
import { hasHomeFolders, HOME_FOLDERS, HOME_SECTION_LABELS, readHomeSections, withHomeSection, type HomeLayout, type HomeSection } from '$lib/data/settings/HomeSections';
import type { Task } from '$lib/data/tasks/Task';
import { noteDateLabel } from '$lib/logic/dates';
import { homeTasks } from '$lib/logic/tasks/homeTasks';
import { localDateOf } from '$lib/logic/time';
import { shell } from '$lib/ui/context';
import { ALL } from '$lib/ui/navigation';
import { lastNoteChange, recentNotes } from '$lib/ui/notes/recentNotes';
import { TasksViewModel } from '$lib/ui/tasks/TasksViewModel.svelte';

/** The most of each part that Home shows: the rest is a tap away. */
const SHOWN = 5;

/** Each part's icon, in the colour of the place it comes from (what is late in red), and the way to all of it. */
export const LOOKS: Record<HomeSection, { icon: string; colour: string; href: string; open: string }> = {
	overdue: { icon: 'warning', colour: 'var(--danger)', href: '/tasks?when=overdue', open: 'Open Tasks' },
	today: { icon: 'taskCircle', colour: '#477bb9', href: '/tasks?when=today', open: 'Open Tasks' },
	next: { icon: 'calendar', colour: '#7d5fb2', href: '/tasks?when=week', open: 'Open Tasks' },
	recent: { icon: 'noteDoc', colour: '#c77c29', href: '/notes', open: 'Open Notes' },
	unfinished: { icon: 'checkbox', colour: '#438776', href: '/notes?content=Open', open: 'Open Notes' }
};

/** A part of Home with what it shows of its tasks or its notes, or [none] in their place. */
export interface HomePart {
	key: HomeSection;
	label: string;
	count: string;
	tasks: Task[];
	notes: NoteHeader[];
	none: string | null;
}

export type HomeModel = ReturnType<typeof useHome>;

/**
 * What Home shows, on a phone and on a computer: the parts chosen for that [layout], with their tasks and notes;
 * and the task open over it. Called as a component starts.
 */
export function useHome(layout: HomeLayout) {
	const { app } = shell();
	const model = new TasksViewModel(app);
	function select(id: TaskId | null) {
		model.show(ALL, 'today', id, null);
	}
	select(null);
	onDestroy(() => model.dispose());

	let values = $state.raw<Record<string, string> | null>(null);
	let notes = $state.raw<NoteHeader[]>([]);
	let edits = $state.raw(new Map<NoteId, number>());
	let open = $state.raw(new Set<NoteId>());
	/** The choice just made, until it is read back: a switch right after another starts from it. */
	let choice = $state.raw<string | null>(null);
	let saving: Promise<unknown> = Promise.resolve();
	$effect(() =>
		app.settings.observeValues().subscribe((v) => {
			values = v;
			if (v[layout.key] === untrack(() => choice)) choice = null;
		})
	);
	$effect(() => app.notes.observeNoteHeaders().subscribe((v) => (notes = v)));
	$effect(() => app.notes.observeEdits().subscribe((v) => (edits = v)));

	const chosen = $derived(choice ?? values?.[layout.key] ?? layout.usual);
	const sections = $derived(readHomeSections(chosen));
	// the notes' texts are read only while the part that needs them is there
	const unfinished = $derived(sections.includes('unfinished'));
	$effect(() => (unfinished ? app.notes.observeContentMatches('Open').subscribe((v) => (open = v)) : undefined));

	const s = $derived(model.uiState);
	const allTasks = $derived(s.allTasks);
	const today = $derived(s.today);
	const tasks = $derived(homeTasks(allTasks, today));
	const spaces = $derived(new Map(s.spaces.map((space) => [space.id, space])));
	const projects = $derived(new Map(s.projects.map((project) => [project.id, project])));
	const written = $derived(recentNotes(notes.filter((note) => !note.archived && note.type !== 'template'), edits));
	const parts = $derived(
		sections
			.map((key): HomePart => {
				const label = HOME_SECTION_LABELS.find((x) => x.key === key)!.label;
				if (key === 'recent' || key === 'unfinished') {
					const all = key === 'recent' ? written : written.filter((n) => open.has(n.id));
					return { key, label, count: '', tasks: [], notes: all.slice(0, SHOWN), none: key === 'recent' ? 'No notes yet. Write one from Add.' : null };
				}
				const all = tasks[key];
				return {
					key,
					label,
					count: key === 'today' ? `${all.length} open` : `${all.length}`,
					tasks: all.slice(0, SHOWN),
					notes: [],
					none: key === 'today' ? 'Nothing due today.' : null
				};
			})
			// today and the last notes say that there are none; the others are there when they have something
			.filter((part) => part.tasks.length > 0 || part.notes.length > 0 || part.none)
	);

	return {
		model,
		select,
		get loaded() {
			return s.loaded && values != null;
		},
		get today() {
			return today;
		},
		get spaces() {
			return spaces;
		},
		get projects() {
			return projects;
		},
		get parts() {
			return parts;
		},
		get sections() {
			return sections;
		},
		show(section: HomeSection | typeof HOME_FOLDERS, shown: boolean) {
			const next = withHomeSection(chosen, section, shown);
			choice = next;
			// one after the other, or the last to be written may not be the last chosen
			saving = saving.then(() => app.settings.setValues({ [layout.key]: next })).catch(() => (choice = null));
		},
		/** The folders over the parts, on a computer. */
		get folders() {
			return hasHomeFolders(chosen);
		},
		/** What to say in place of the parts, when there is none. */
		get nothing(): string | null {
			return parts.length > 0 ? null : sections.length === 0 ? 'Home has nothing chosen to show.' : 'Nothing here right now.';
		},
		/** When [note] was last written, in short. */
		noteDate(note: NoteHeader): string | undefined {
			const at = lastNoteChange(note, edits);
			return at ? noteDateLabel(localDateOf(new Date(at)), today) : undefined;
		}
	};
}
