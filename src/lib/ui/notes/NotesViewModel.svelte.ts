import type { AppContainer } from '$lib/app/AppContainer';
import { first } from '$lib/data/Flow';
import type { NoteId } from '$lib/data/ids';
import type { NoteHeader } from '$lib/data/notes/Note';
import type { Project } from '$lib/data/projects/Project';
import { SAVED_NOTE_FILTERS, savedNoteFilters } from '$lib/data/settings/SavedFilters';
import { dayNoteTitle, dayOfNote } from '$lib/logic/notes/dayNote';
import { NO_NOTE_FILTERS, anyNoteFilter, noteMatches, type NoteFilters } from '$lib/logic/notes/NoteFilters';
import { projectsOfNote } from '$lib/logic/notes/noteProjects';
import { noteWhen, type NoteWhen } from '$lib/logic/pool/noteWhen';
import { tagKey } from '$lib/logic/pool/PoolLine';
import { localDateOf } from '$lib/logic/time';
import type { LineViewModel } from '$lib/ui/pool/LineViewModel.svelte';
import type { ShellViewModel } from '$lib/ui/shell/ShellViewModel.svelte';
import { lastNoteChange, recentNotes } from './recentNotes';

/** A note, with the projects it is in. */
export interface ListedNote {
	note: NoteHeader;
	projects: Project[];
}

/** A line of the list: when what follows was written, or a note. */
export type NoteLine = { kind: 'title'; key: string; when: NoteWhen; count: number } | { kind: 'note'; key: string; listed: ListedNote };

/** Notes: those of the place shown, by when they were last written. One for the app's life. */
export class NotesViewModel {
	loaded = $state(false);
	filters = $state.raw<NoteFilters>(NO_NOTE_FILTERS);
	/** Only the notes of the days. */
	diary = $state(false);
	/** Where the list was scrolled to, for the way back to it from a note. */
	scroll = 0;

	private notes = $state.raw<NoteHeader[]>([]);
	private edits = $state.raw<ReadonlyMap<NoteId, number>>(new Map());

	/** Every note, templates and archive too, the last one written first. */
	all: ListedNote[] = $derived.by(() => {
		const { projects } = this.shell.pool;
		return recentNotes(this.notes, this.edits).map((note) => ({ note, projects: projectsOfNote(note.space, note.projectId, note.tags, projects) }));
	});
	templates = $derived(this.all.filter(({ note }) => note.type === 'template'));
	archived = $derived(this.all.filter(({ note }) => note.archived && note.type !== 'template'));
	/** Those of the place shown. */
	here: ListedNote[] = $derived.by(() => {
		const { space, tag } = this.line.place;
		return this.all.filter(
			({ note, projects }) => !note.archived && note.type !== 'template' && (space == null || note.space === space) && (tag == null || projects.some((p) => tagKey(p.name) === tag))
		);
	});
	/** What some of them are, to be chosen. */
	someToDo = $derived(this.here.some(({ note }) => note.todoDone < note.todoTotal));
	someDiary = $derived(this.here.some(({ note }) => dayOfNote(note.title) != null));
	/** The projects with notes here. */
	projects: Set<string> = $derived(new Set(this.here.flatMap((n) => n.projects.map((p) => tagKey(p.name)))));
	/** The one of a kind there is none of here is as if it weren't chosen: it is there again where it has some. */
	onlyDiary = $derived(this.diary && this.someDiary);
	filtering = $derived(this.onlyDiary || anyNoteFilter(this.filters));
	shown: ListedNote[] = $derived(this.filtering ? this.here.filter(({ note }) => (!this.onlyDiary || dayOfNote(note.title) != null) && noteMatches(this.filters, note)) : this.here);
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
		private readonly shell: ShellViewModel,
		private readonly line: LineViewModel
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

	clearFilters() {
		this.filters = NO_NOTE_FILTERS;
		this.diary = false;
	}

	private making: Promise<NoteId | null> | null = null;

	/**
	 * The note of today, made if it isn't there: one for the day, whatever space is shown. A new one goes in the space
	 * shown, the usual one or the first, but never by itself where others would see it. Null with no space to put it in.
	 */
	todayNote(): Promise<NoteId | null> {
		return (this.making ??= this.findOrMakeToday().finally(() => (this.making = null)));
	}

	private async findOrMakeToday(): Promise<NoteId | null> {
		const title = dayNoteTitle(this.shell.today);
		const { spaces } = this.shell.pool;
		const own = spaces.filter((s) => s.people.length === 0).map((s) => s.id);
		const there = (await first(this.app.notes.observeNoteHeaders())).filter((n) => n.title === title && !n.archived && n.type !== 'template');
		const found = there.find((n) => own.includes(n.space)) ?? there[0];
		if (found) return found.id;
		const space = [this.line.place.space, this.shell.settings.currentSpace].find((s) => s != null && own.includes(s)) ?? own[0] ?? spaces[0]?.id;
		if (space == null) return null;
		const made = await this.app.notes.add({ space, title, body: '', pinned: false, projectId: null, type: 'note', archived: false });
		return made.id;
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
