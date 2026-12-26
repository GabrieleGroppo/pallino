import type { AppContainer } from '$lib/app/AppContainer';
import type { NoteId } from '$lib/data/ids';
import { putAway, type NoteHeader } from '$lib/data/notes/Note';
import type { Project } from '$lib/data/projects/Project';
import { SAVED_NOTE_FILTERS, savedNoteFilters } from '$lib/data/settings/SavedFilters';
import { NO_NOTE_FILTERS, anyNoteFilter, noteMatches, type NoteFilters } from '$lib/logic/notes/NoteFilters';
import { projectOfNote } from '$lib/logic/notes/noteProjects';
import { noteWhen, type NoteWhen } from '$lib/logic/pool/noteWhen';
import { tagKey } from '$lib/logic/pool/PoolLine';
import { localDateOf } from '$lib/logic/time';
import type { ShellViewModel } from '$lib/ui/shell/ShellViewModel.svelte';
import { lastNoteChange, recentNotes } from './recentNotes';

/** A note, with the project it is in. */
export interface ListedNote {
	note: NoteHeader;
	project: Project | null;
}

/** A line of the list: when what follows was written, or a note. */
export type NoteLine = { kind: 'title'; key: string; when: NoteWhen; count: number } | { kind: 'note'; key: string; listed: ListedNote };

/** Notes: those of the place shown, by when they were last written. One for the app's life. */
export class NotesViewModel {
	loaded = $state(false);
	filters = $state.raw<NoteFilters>(NO_NOTE_FILTERS);
	/** Where the list was scrolled to, for the way back to it from a note. */
	scroll = 0;

	private notes = $state.raw<NoteHeader[]>([]);
	private edits = $state.raw<ReadonlyMap<NoteId, number>>(new Map());

	/** Every note, the ones put away too (putAway in data/notes/Note.ts), the last one written first. */
	all: ListedNote[] = $derived.by(() => {
		const { projects } = this.shell.pool;
		return recentNotes(this.notes, this.edits).map((note) => ({ note, project: projectOfNote(note.space, note.projectId, note.tags, projects) }));
	});
	/** Those of the place shown. */
	here: ListedNote[] = $derived.by(() => {
		const { space, tag } = this.shell.place;
		return this.all.filter(({ note, project }) => !putAway(note) && (space == null || note.space === space) && (tag == null || (project != null && tagKey(project.name) === tag)));
	});
	/** The projects with notes here. */
	projects: Set<string> = $derived(new Set(this.here.flatMap((n) => (n.project ? [tagKey(n.project.name)] : []))));
	filtering = $derived(anyNoteFilter(this.filters));
	shown: ListedNote[] = $derived(this.filtering ? this.here.filter(({ note }) => noteMatches(this.filters, note)) : this.here);
	kept = $derived.by(() => savedNoteFilters.read(this.shell.values[SAVED_NOTE_FILTERS]));

	lines: NoteLine[] = $derived.by(() => {
		const { today } = this.shell;
		const sections = new Map<string, { when: NoteWhen; notes: ListedNote[] }>();
		for (const listed of this.shown) {
			const at = lastNoteChange(listed.note, this.edits);
			const when = noteWhen(at > 0 ? localDateOf(new Date(at)) : null, today);
			const s = sections.get(when.key);
			if (s) s.notes.push(listed);
			else sections.set(when.key, { when, notes: [listed] });
		}
		return [...sections.values()].flatMap(({ when, notes }): NoteLine[] => [
			{ kind: 'title', key: when.key, when, count: notes.length },
			...notes.map((listed): NoteLine => ({ kind: 'note', key: listed.note.id, listed }))
		]);
	});

	private readonly stops: (() => void)[];

	constructor(
		private readonly app: AppContainer,
		private readonly shell: ShellViewModel
	) {
		this.stops = [
			app.notes.observeNoteHeaders().subscribe((v) => {
				this.notes = v;
				this.loaded = true;
			}),
			app.notes.observeEdits().subscribe((v) => (this.edits = new Map(v)))
		];
	}

	dispose() {
		this.stops.forEach((s) => s());
	}

	private get keptRow() {
		return this.shell.values[SAVED_NOTE_FILTERS];
	}

	private saveKept(row: string) {
		void this.app.settings.setValues({ [SAVED_NOTE_FILTERS]: row });
	}

	keep(name: string) {
		this.saveKept(savedNoteFilters.keep(this.keptRow, name, this.filters));
	}

	renameKept(id: string, name: string) {
		this.saveKept(savedNoteFilters.rename(this.keptRow, id, name));
	}

	/** Drops the one kept as [id]; returns how to have it back. */
	dropKept(id: string): () => void {
		const row = this.keptRow ?? '';
		this.saveKept(savedNoteFilters.without(row, id));
		return () => this.saveKept(row);
	}
}
