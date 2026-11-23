import type { AppContainer } from '$lib/app/AppContainer';
import type { NoteId } from '$lib/data/ids';
import type { NoteHeader } from '$lib/data/notes/Note';
import type { Project } from '$lib/data/projects/Project';
import type { Space } from '$lib/data/spaces/Space';
import { NO_NOTE_FILTERS, noteMatches, type NoteContent, type NoteFilters } from '$lib/logic/notes/NoteFilters';
import { NO_PROJECT } from '$lib/logic/tasks/TaskFilters';
import type { NoteKind, Scope } from '$lib/ui/navigation';

export interface NoteQuick {
	pinned: boolean;
	/** Only the notes that aren't pinned (Filters → Pinned → Not pinned, as on the phone). */
	unpinned?: boolean;
	/** A project's id, NO_PROJECT for the notes without one, or null: the sidebar's project is the scope's. */
	project?: string | null;
	open: boolean;
	archived: boolean;
	/** The templates instead of the notes (Notes → Templates, as on the phone). */
	templates?: boolean;
	tag: string | null;
	content: NoteContent;
}

export interface NotesUiState {
	loaded: boolean;
	title: string;
	subtitle: string;
	pinned: NoteHeader[];
	others: NoteHeader[];
	spaces: Map<string, Space>;
	projects: Map<string, Project>;
	tags: string[];
	/** How many of each kind the scope has (in the archive, how many archived ones): what the tabs show. */
	kinds: Record<NoteKind, number>;
	space: Space | null;
	quick: NoteQuick;
	edits: Map<NoteId, number>;
}

/** Where a list was scrolled to, for the way back to it: the offset and the rows' measured sizes. */
export interface NotesScroll {
	/** The list it belongs to: its address (kind, scope and filters). */
	key: string;
	offset: number;
	measurements: unknown[];
}

const KIND: Record<NoteKind, NoteFilters['kind']> = { all: 'Any', notes: 'Text', lists: 'Lists', bookmarks: 'Bookmarks' };
const NOUN: Record<NoteKind, [string, string]> = {
	all: ['note', 'notes'],
	notes: ['note', 'notes'],
	lists: ['list', 'lists'],
	bookmarks: ['bookmark', 'bookmarks']
};
const TYPE: Record<NoteFilters['kind'], NoteHeader['type'] | null> = { Any: null, Text: 'note', Lists: 'list', Bookmarks: 'bookmark' };
const KIND_OF: Partial<Record<NoteHeader['type'], NoteKind>> = { note: 'notes', list: 'lists', bookmark: 'bookmarks' };

/**
 * Notes, with its lists and bookmarks (ui/notes/NotesViewModel.kt): the cards of a scope, pinned ones first. The frame keeps
 * one for the app's life, so opening a note and coming back finds the list as it was; while no list is shown it
 * works out nothing, and only notes it what changed.
 */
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
		kinds: { all: 0, notes: 0, lists: 0, bookmarks: 0 },
		space: null,
		quick: { pinned: false, open: false, archived: false, tag: null, content: 'Any' },
		edits: new Map()
	});

	/** Where the list shown last was scrolled to, kept here by the screen when it goes. */
	scroll: NotesScroll | null = null;

	private notes: NoteHeader[] = [];
	private spaces: Space[] = [];
	private projects: Project[] = [];
	private edits = new Map<NoteId, number>();
	private kind: NoteKind = 'all';
	private scope: Scope = { space: null, project: null };
	private quick: NoteQuick = { pinned: false, open: false, archived: false, tag: null, content: 'Any' };
	private seen = 0;
	private readonly stops: (() => void)[] = [];
	/** The checklist filter asked of the worker, and the notes that match it once it answers. */
	private content: NoteContent = 'Any';
	private contentMatches: Set<NoteId> | null = null;
	private stopContent: (() => void) | null = null;
	/** The screen showing the list, if one is: one may come before the one before it has gone. */
	private shownBy: object | null = null;
	private dirty = true;

	constructor(private readonly app: AppContainer) {
		const got = (bit: number, assign: () => void) => {
			assign();
			this.seen |= 1 << bit;
			this.changed();
		};
		this.stops.push(
			app.notes.observeNoteHeaders().subscribe((v) => got(0, () => (this.notes = v))),
			app.spaces.observeSpaces().subscribe((v) => got(1, () => (this.spaces = v))),
			app.projects.observeProjects().subscribe((v) => got(2, () => (this.projects = v))),
			app.notes.observeEdits().subscribe((v) => got(3, () => (this.edits = v)))
		);
	}

	dispose() {
		this.stops.forEach((s) => s());
		this.stopContent?.();
	}

	/**
	 * A list screen ([by]) shows the notes of [kind] in [scope] with [quick]: the cards are worked out now, and again on
	 * each change.
	 */
	show(by: object, kind: NoteKind, scope: Scope, quick: NoteQuick) {
		this.shownBy = by;
		this.kind = kind;
		this.scope = scope;
		this.quick = quick;
		this.watchContent(quick.open ? 'Open' : quick.content);
		this.dirty = true;
		this.compute();
	}

	/** The screen [by] has gone (a note is open): changes wait until a list is shown again. */
	hide(by: object) {
		if (this.shownBy !== by) return;
		this.shownBy = null;
		// the checklist filter reads every text after each change: not while nobody sees it
		this.watchContent('Any');
	}

	togglePin(n: NoteHeader) {
		return this.app.notes.setPinned(n.id, !n.pinned);
	}

	private watchContent(content: NoteContent) {
		if (content === this.content && (content === 'Any' || this.stopContent)) return;
		this.stopContent?.();
		this.stopContent = null;
		this.content = content;
		this.contentMatches = null;
		if (content === 'Any') return;
		this.stopContent = this.app.notes.observeContentMatches(content).subscribe((ids) => {
			this.contentMatches = ids;
			this.changed();
		});
	}

	private changed() {
		this.dirty = true;
		if (this.shownBy) this.compute();
	}

	private compute() {
		if (!this.dirty || this.seen !== 0b1111) return;
		// a checklist filter waits for the worker's answer: the list doesn't show every note in the meantime
		if (this.content !== 'Any' && this.contentMatches == null) return;
		this.dirty = false;
		const space = this.spaces.find((s) => s.id === this.scope.space) ?? null;
		const project = this.projects.find((p) => p.id === this.scope.project) ?? null;
		const inbox = this.scope.inbox === true && space != null;
		const filters: NoteFilters = {
			...NO_NOTE_FILTERS,
			kind: KIND[this.kind],
			pin: this.quick.pinned ? 'Pinned' : this.quick.unpinned ? 'Unpinned' : 'Any',
			project: project?.id ?? (inbox ? NO_PROJECT : (this.quick.project ?? null)),
			tag: this.quick.tag,
			content: this.content
		};
		const matches = this.contentMatches;
		const templates = this.quick.templates === true;
		const inScope = this.notes.filter((n) => (!space || n.space === space.id) && (templates ? n.type === 'template' : n.archived === this.quick.archived));
		// the templates have their library: the filters of a project and a tag, none of the notes' others
		const shown = templates
			? inScope.filter((n) => noteMatches({ ...NO_NOTE_FILTERS, project: filters.project, tag: filters.tag }, { ...n, type: 'note' }))
			: inScope.filter((n) => noteMatches(filters, n, (x) => matches?.has(x.id) ?? true));
		const tags = new Map<string, string>();
		const type = templates ? 'template' : TYPE[filters.kind];
		const kinds: Record<NoteKind, number> = { all: 0, notes: 0, lists: 0, bookmarks: 0 };
		for (const n of inScope) {
			const of = KIND_OF[n.type];
			// a template is not a note: the library counts its own
			if (of == null && !templates) continue;
			if (of && (inbox ? n.projectId == null : !project || n.projectId === project.id)) {
				kinds.all++;
				kinds[of]++;
			}
			if (type == null || n.type === type) for (const t of n.filterTags) if (!tags.has(t.toLowerCase())) tags.set(t.toLowerCase(), t);
		}
		const [one, many] = templates ? ['template', 'templates'] : NOUN[this.kind];
		/** What the list is of, inside the space. */
		const part = project ? project.name : inbox ? 'Inbox' : null;
		const where = part ? ` · ${space?.name ?? ''}` : space ? '' : ' · all spaces';
		this.uiState = {
			loaded: true,
			title: templates ? 'Templates' : (this.quick.archived ? 'Archived ' : project || space ? '' : 'All ') + (part ?? (space ? space.name : many)),
			subtitle: `${shown.length} ${shown.length === 1 ? one : many}${templates && space ? ` · ${part ? `${part} · ` : ''}${space.name}` : where}`,
			pinned: this.quick.archived || templates ? [] : shown.filter((n) => n.pinned),
			others: this.quick.archived || templates ? shown : shown.filter((n) => !n.pinned),
			spaces: new Map(this.spaces.map((s) => [s.id, s])),
			projects: new Map(this.projects.map((p) => [p.id, p])),
			tags: [...tags.values()].sort((a, b) => a.localeCompare(b)),
			kinds,
			space,
			quick: this.quick,
			edits: this.edits
		};
	}
}
