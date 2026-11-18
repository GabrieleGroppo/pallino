import type { AppContainer } from '$lib/app/AppContainer';
import type { NoteId } from '$lib/data/ids';
import type { Note } from '$lib/data/notes/Note';
import type { Project } from '$lib/data/projects/Project';
import type { Space } from '$lib/data/spaces/Space';
import { NO_NOTE_FILTERS, noteMatches, type NoteContent, type NoteFilters } from '$lib/logic/notes/NoteFilters';
import { filterTags } from '$lib/logic/notes/NoteLanguage';
import type { Scope, Section } from '$lib/ui/navigation';

export interface NoteQuick {
	pinned: boolean;
	/** Only the notes that aren't pinned (Filters → Pinned → Not pinned, as on the phone). */
	unpinned?: boolean;
	/** A project's id, NO_PROJECT for the notes without one, or null: the sidebar's project is the scope's. */
	project?: string | null;
	open: boolean;
	archived: boolean;
	tag: string | null;
	content: NoteContent;
}

export interface NotesUiState {
	loaded: boolean;
	title: string;
	subtitle: string;
	pinned: Note[];
	others: Note[];
	spaces: Map<string, Space>;
	projects: Map<string, Project>;
	tags: string[];
	space: Space | null;
	quick: NoteQuick;
	edits: Map<NoteId, number>;
}

const KIND: Record<Exclude<Section, 'tasks'>, NoteFilters['kind']> = { notes: 'Text', lists: 'Lists', bookmarks: 'Bookmarks' };
const NOUN: Record<Exclude<Section, 'tasks'>, [string, string]> = {
	notes: ['note', 'notes'],
	lists: ['list', 'lists'],
	bookmarks: ['bookmark', 'bookmarks']
};

/** Notes, Lists and Bookmarks (ui/notes/NotesViewModel.kt): the cards of a scope, pinned ones first. */
export class NotesViewModel {
	uiState = $state.raw<NotesUiState>({
		loaded: false,
		title: '',
		subtitle: '',
		pinned: [],
		others: [],
		spaces: new Map(),
		projects: new Map(),
		tags: [],
		space: null,
		quick: { pinned: false, open: false, archived: false, tag: null, content: 'Any' },
		edits: new Map()
	});

	private notes: Note[] = [];
	private spaces: Space[] = [];
	private projects: Project[] = [];
	private edits = new Map<NoteId, number>();
	private section: Exclude<Section, 'tasks'> = 'notes';
	private scope: Scope = { space: null, project: null };
	private quick: NoteQuick = { pinned: false, open: false, archived: false, tag: null, content: 'Any' };
	private seen = 0;
	private readonly stops: (() => void)[] = [];

	constructor(private readonly app: AppContainer) {
		const got = (bit: number, assign: () => void) => {
			assign();
			this.seen |= 1 << bit;
			this.compute();
		};
		this.stops.push(
			app.notes.observeNotes().subscribe((v) => got(0, () => (this.notes = v))),
			app.spaces.observeSpaces().subscribe((v) => got(1, () => (this.spaces = v))),
			app.projects.observeProjects().subscribe((v) => got(2, () => (this.projects = v))),
			app.notes.observeEdits().subscribe((v) => got(3, () => (this.edits = v)))
		);
	}

	dispose() {
		this.stops.forEach((s) => s());
	}

	show(section: Exclude<Section, 'tasks'>, scope: Scope, quick: NoteQuick) {
		this.section = section;
		this.scope = scope;
		this.quick = quick;
		this.compute();
	}

	togglePin(n: Note) {
		return this.app.notes.update({ ...n, pinned: !n.pinned });
	}

	private compute() {
		if (this.seen !== 0b1111) return;
		const space = this.spaces.find((s) => s.id === this.scope.space) ?? null;
		const project = this.projects.find((p) => p.id === this.scope.project) ?? null;
		const filters: NoteFilters = {
			...NO_NOTE_FILTERS,
			kind: KIND[this.section],
			pin: this.quick.pinned ? 'Pinned' : this.quick.unpinned ? 'Unpinned' : 'Any',
			project: project?.id ?? this.quick.project ?? null,
			tag: this.quick.tag,
			content: this.quick.open ? 'Open' : this.quick.content
		};
		const inScope = this.notes.filter((n) => (!space || n.space === space.id) && n.archived === this.quick.archived);
		const shown = inScope.filter((n) => noteMatches(filters, n));
		const tags = new Map<string, string>();
		for (const n of inScope) if (n.type === (filters.kind === 'Lists' ? 'list' : filters.kind === 'Bookmarks' ? 'bookmark' : 'note')) {
			for (const t of filterTags(n)) if (!tags.has(t.toLowerCase())) tags.set(t.toLowerCase(), t);
		}
		const [one, many] = NOUN[this.section];
		const where = project ? ` · ${space?.name ?? ''}` : space ? '' : ' · all spaces';
		this.uiState = {
			loaded: true,
			title: (this.quick.archived ? 'Archived ' : project || space ? '' : 'All ') + (project ? project.name : space ? space.name : many),
			subtitle: `${shown.length} ${shown.length === 1 ? one : many}${where}`,
			pinned: this.quick.archived ? [] : shown.filter((n) => n.pinned),
			others: this.quick.archived ? shown : shown.filter((n) => !n.pinned),
			spaces: new Map(this.spaces.map((s) => [s.id, s])),
			projects: new Map(this.projects.map((p) => [p.id, p])),
			tags: [...tags.values()].sort((a, b) => a.localeCompare(b)),
			space,
			quick: this.quick,
			edits: this.edits
		};
	}
}
