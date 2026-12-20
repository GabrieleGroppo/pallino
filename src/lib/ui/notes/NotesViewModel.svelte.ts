import type { AppContainer } from '$lib/app/AppContainer';
import { newSavedFilterId, type NoteId } from '$lib/data/ids';
import type { NoteHeader } from '$lib/data/notes/Note';
import type { Project } from '$lib/data/projects/Project';
import {
	appliesHere,
	encodeSavedFilters,
	readSavedFilters,
	sameFilters,
	SAVED_NOTE_FILTERS,
	withFilter,
	withoutFilter,
	type SavedNoteFilter,
	type SavedNoteFilters
} from '$lib/data/settings/SavedNoteFilters';
import { first } from '$lib/data/Flow';
import type { Space } from '$lib/data/spaces/Space';
import { anyInTab, NO_NOTE_FILTERS, noteMatches, type NoteContent, type NoteFilters } from '$lib/logic/notes/NoteFilters';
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
	/** The filters as they are applied: what a kept one keeps of them. */
	filters: NoteFilters;
	/** The filters the user kept, without those on a tag nothing here has; and the one that is applied, if any is. */
	saved: SavedNoteFilter[];
	applied: SavedNoteFilter | null;
	/** The names of every filter kept, those not shown here too: a name is there once. */
	savedNames: string[];
	edits: Map<NoteId, number>;
}

/** Where a list was scrolled to, for the way back to it: the offset and the rows' measured sizes. */
export interface NotesScroll {
	/** The list it belongs to: its address (kind, scope and filters). */
	key: string;
	offset: number;
	measurements: unknown[];
}

const KIND: Record<NoteKind, NoteFilters['kind']> = { notes: 'Text', bookmarks: 'Bookmarks' };
const NOUN: Record<NoteKind, [string, string]> = {
	notes: ['note', 'notes'],
	bookmarks: ['bookmark', 'bookmarks']
};
// a list made when lists were a kind of their own is a note
const TYPES: Record<NoteFilters['kind'], NoteHeader['type'][] | null> = { Any: null, Text: ['note', 'list'], Bookmarks: ['bookmark'] };
const KIND_OF: Partial<Record<NoteHeader['type'], NoteKind>> = { note: 'notes', list: 'notes', bookmark: 'bookmarks' };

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
		kinds: { notes: 0, bookmarks: 0 },
		space: null,
		quick: { pinned: false, open: false, archived: false, tag: null, content: 'Any' },
		filters: NO_NOTE_FILTERS,
		saved: [],
		applied: null,
		savedNames: [],
		edits: new Map()
	});

	/** Where the list shown last was scrolled to, kept here by the screen when it goes. */
	scroll: NotesScroll | null = null;

	private notes: NoteHeader[] = [];
	private spaces: Space[] = [];
	private projects: Project[] = [];
	private edits = new Map<NoteId, number>();
	private saved: SavedNoteFilters = [];
	private savedText = '';
	private kind: NoteKind = 'notes';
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
			app.notes.observeEdits().subscribe((v) => got(3, () => (this.edits = v))),
			// every preference is in there: only this one's change is the list's
			app.settings.observeValues().subscribe((rows) => {
				const text = rows[SAVED_NOTE_FILTERS] ?? '';
				if (text === this.savedText) return;
				this.savedText = text;
				this.saved = readSavedFilters(text);
				this.changed();
			})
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

	/** Keeps the filters applied now as [name], in the place of the one with that name. */
	saveFilter(name: string) {
		const filter: SavedNoteFilter = { id: newSavedFilterId(), name, filters: this.uiState.filters };
		return this.updateSaved((all) => withFilter(all, filter));
	}

	renameFilter(id: string, name: string) {
		return this.updateSaved((all) => {
			const filter = all.find((f) => f.id === id);
			return filter ? withFilter(all, { ...filter, name }) : all;
		});
	}

	/** Returns the way back: the filter in the place it had. */
	async deleteFilter(id: string): Promise<(() => Promise<void>) | null> {
		let at = -1;
		let filter: SavedNoteFilter | undefined;
		await this.updateSaved((all) => {
			at = all.findIndex((f) => f.id === id);
			filter = all[at];
			return withoutFilter(all, id);
		});
		const gone = filter;
		return gone ? () => this.updateSaved((all) => withFilter(all, gone, at)) : null;
	}

	/** [change] on what is kept now, which another tab may have changed. */
	private async updateSaved(change: (all: SavedNoteFilters) => SavedNoteFilters): Promise<void> {
		const rows = await first(this.app.settings.observeValues());
		await this.app.settings.setValues({ [SAVED_NOTE_FILTERS]: encodeSavedFilters(change(readSavedFilters(rows[SAVED_NOTE_FILTERS]))) });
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
		const types = templates ? ['template'] : TYPES[filters.kind];
		const kinds: Record<NoteKind, number> = { notes: 0, bookmarks: 0 };
		for (const n of inScope) {
			const of = KIND_OF[n.type];
			// a template is not a note: the library counts its own
			if (of == null && !templates) continue;
			if (of && (inbox ? n.projectId == null : !project || n.projectId === project.id)) {
				kinds[of]++;
			}
			if (types == null || types.includes(n.type)) for (const t of n.filterTags) if (!tags.has(t.toLowerCase())) tags.set(t.toLowerCase(), t);
		}
		const [one, many] = templates ? ['template', 'templates'] : NOUN[this.kind];
		// the filters kept are of a tab too: those of bookmarks there, the others (including legacy 'Any') on notes
		const tabKind = KIND[this.kind];
		const saved = this.saved
			.filter((f) => (f.filters.kind === 'Bookmarks' ? 'Bookmarks' : 'Text') === tabKind)
			.map((f) => ({ ...f, filters: { ...f.filters, kind: tabKind } }))
			.filter((f) => anyInTab(f.filters) && appliesHere(f, [...tags.values()]));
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
			filters,
			saved,
			applied: saved.find((f) => sameFilters(f.filters, filters)) ?? null,
			savedNames: this.saved.map((f) => f.name),
			edits: this.edits
		};
	}
}
