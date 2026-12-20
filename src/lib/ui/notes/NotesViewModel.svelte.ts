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
import { anyBesidesProject, anyNoteFilter, NO_NOTE_FILTERS, noteMatches, type NoteContent, type NoteFilters } from '$lib/logic/notes/NoteFilters';
import { NO_PROJECT } from '$lib/logic/tasks/TaskFilters';
import type { Scope } from '$lib/ui/navigation';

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
	/** A space's notes of all its projects as folders (its inbox, then each project), rather than every note. */
	folders?: boolean;
}

/** A folder of a space's notes: its inbox ([project] null) or one of its projects, with the first titles in it. */
export interface NoteFolder {
	key: string;
	project: Project | null;
	name: string;
	count: number;
	/** The first notes' titles, in the list's order. */
	titles: string[];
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
	space: Space | null;
	/** The folders shown in place of the notes, or null for the notes. */
	folders: NoteFolder[] | null;
	quick: NoteQuick;
	/** The filters as they are applied: what a kept one keeps of them. */
	filters: NoteFilters;
	/** The filters the user kept, without those on a tag nothing here has; and the one that is applied, if any is. */
	saved: SavedNoteFilter[];
	applied: SavedNoteFilter | null;
	/** Every filter kept, those not shown here too (Filters renames and deletes them); a name is there once. */
	allSaved: SavedNoteFilter[];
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

/** How many titles a folder shows. */
const FOLDER_TITLES = 3;

/**
 * Notes (ui/notes/NotesViewModel.kt): the cards of a scope, pinned ones first; a space's notes of every project, as
 * folders when asked. The frame keeps one for the app's life, so opening a note and coming back finds the list as it
 * was; while no list is shown it works out nothing, and only notes what changed.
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
		space: null,
		folders: null,
		quick: { pinned: false, open: false, archived: false, tag: null, content: 'Any' },
		filters: NO_NOTE_FILTERS,
		saved: [],
		applied: null,
		allSaved: [],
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
	 * A list screen ([by]) shows the notes in [scope] with [quick]: the cards are worked out now, and again on each change.
	 */
	show(by: object, scope: Scope, quick: NoteQuick) {
		this.shownBy = by;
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
		for (const n of inScope) {
			// a template is not a note, nor a note a template: each list has its own tags
			if ((n.type === 'template') !== templates) continue;
			for (const t of n.filterTags) if (!tags.has(t.toLowerCase())) tags.set(t.toLowerCase(), t);
		}
		const [one, many] = templates ? ['template', 'templates'] : ['note', 'notes'];
		const saved = this.saved.filter((f) => anyBesidesProject(f.filters) && appliesHere(f, [...tags.values()]));
		/** What the list is of, inside the space. */
		const part = project ? project.name : inbox ? 'Inbox' : null;
		const where = part ? ` · ${space?.name ?? ''}` : space ? '' : ' · all spaces';
		const folders =
			this.quick.folders && space && !project && !inbox && !templates && !this.quick.archived && !anyNoteFilter(filters)
				? this.foldersOf(space, shown)
				: null;
		const projectsHere = folders ? folders.length - 1 : 0;
		this.uiState = {
			loaded: true,
			title: templates ? 'Templates' : (this.quick.archived ? 'Archived ' : project || space ? '' : 'All ') + (part ?? (space ? space.name : many)),
			subtitle: folders
				? `${shown.length} ${shown.length === 1 ? one : many} · ${projectsHere} ${projectsHere === 1 ? 'project' : 'projects'}`
				: `${shown.length} ${shown.length === 1 ? one : many}${templates && space ? ` · ${part ? `${part} · ` : ''}${space.name}` : where}`,
			pinned: this.quick.archived || templates ? [] : shown.filter((n) => n.pinned),
			others: this.quick.archived || templates ? shown : shown.filter((n) => !n.pinned),
			spaces: new Map(this.spaces.map((s) => [s.id, s])),
			projects: new Map(this.projects.map((p) => [p.id, p])),
			tags: [...tags.values()].sort((a, b) => a.localeCompare(b)),
			space,
			folders,
			quick: this.quick,
			filters,
			saved,
			applied: saved.find((f) => sameFilters(f.filters, filters)) ?? null,
			allSaved: [...this.saved],
			savedNames: this.saved.map((f) => f.name),
			edits: this.edits
		};
	}

	/** [space]'s inbox, then each of its projects in their order, with the notes of [shown] in each. */
	private foldersOf(space: Space, shown: NoteHeader[]): NoteFolder[] {
		const projects = this.projects.filter((p) => p.space === space.id);
		const folders = new Map<string, NoteFolder>([['inbox', { key: 'inbox', project: null, name: 'Inbox', count: 0, titles: [] }]]);
		for (const p of projects) folders.set(p.id, { key: p.id, project: p, name: p.name, count: 0, titles: [] });
		for (const n of shown) {
			// a project of another space (an import gone wrong) is the inbox's
			const f = folders.get(n.projectId ?? 'inbox') ?? folders.get('inbox')!;
			f.count++;
			if (f.titles.length < FOLDER_TITLES) f.titles.push(n.title);
		}
		return [...folders.values()];
	}
}
