import type { AppContainer } from '$lib/app/AppContainer';
import type { ProjectId, SpaceId } from '$lib/data/ids';
import type { Note, NoteCount } from '$lib/data/notes/Note';
import type { Project } from '$lib/data/projects/Project';
import { initialsOf, type AppSettings, DEFAULT_SETTINGS } from '$lib/data/settings/AppSettings';
import type { Space } from '$lib/data/spaces/Space';
import type { TaskCount } from '$lib/data/tasks/Task';
import type { Section } from '$lib/ui/navigation';

export interface SidebarProject {
	id: ProjectId;
	name: string;
	count: number;
}

export interface SidebarSpace {
	space: Space;
	count: number;
	projects: SidebarProject[];
}

export interface ShellUiState {
	loaded: boolean;
	/** 'memory' when the browser can't keep the data (a private window). */
	storage: 'opfs-sahpool' | 'memory' | null;
	error: string | null;
	settings: AppSettings;
	userName: string;
	initials: string;
	/** Open tasks; notes, lists and bookmarks out of the archive. */
	counts: Record<Section, number>;
	/** The spaces with what the section shown has in each. */
	spaces: SidebarSpace[];
	allCount: number;
	/** Pallino Cloud, in a word under the name: null when signed out. */
	cloud: string | null;
}

const NOTE_TYPE: Record<Exclude<Section, 'tasks'>, Note['type']> = { notes: 'note', lists: 'list', bookmarks: 'bookmark' };

/** The frame of every screen: who the user is, the sections and the spaces with their counts. */
export class ShellViewModel {
	uiState = $state.raw<ShellUiState>({
		loaded: false,
		storage: null,
		error: null,
		settings: DEFAULT_SETTINGS,
		userName: '',
		initials: '?',
		counts: { tasks: 0, notes: 0, lists: 0, bookmarks: 0 },
		spaces: [],
		allCount: 0,
		cloud: null
	});
	private signedIn: 'in' | 'out' | 'expired' = 'out';
	private syncWord = 'Synced';

	private taskCounts: TaskCount[] = [];
	private noteCounts: NoteCount[] = [];
	private spaces: Space[] = [];
	private projects: Project[] = [];
	private settings: AppSettings = DEFAULT_SETTINGS;
	private section: Section = 'tasks';
	private got = { taskCounts: false, noteCounts: false, spaces: false, projects: false, settings: false };
	private readonly stops: (() => void)[] = [];

	constructor(private readonly app: AppContainer) {
		app.ready.then(
			(info) => this.set({ storage: info.storage }),
			(e) => this.set({ error: String(e?.message ?? e) })
		);
		const cloudWord = () => this.set({ cloud: this.signedIn === 'out' ? null : this.signedIn === 'expired' ? 'Sign in again' : this.syncWord });
		this.stops.push(
			app.cloud.observeAccount().subscribe((a) => {
				this.signedIn = a.kind === 'signedIn' ? 'in' : a.kind === 'expired' ? 'expired' : 'out';
				cloudWord();
			}),
			app.cloud.observeStatus().subscribe((st) => {
				this.syncWord =
					st.phase === 'syncing' ? 'Syncing…' : st.phase === 'failed' ? (st.error?.kind === 'unreachable' ? 'Offline: will sync' : 'Not synced') : 'Synced';
				cloudWord();
			})
		);
		// the counts come from the database as counts: the frame waits for neither the tasks nor the notes
		this.stops.push(
			app.settings.observeSettings().subscribe((v) => this.got1('settings', () => (this.settings = v))),
			app.spaces.observeSpaces().subscribe((v) => this.got1('spaces', () => (this.spaces = v))),
			app.projects.observeProjects().subscribe((v) => this.got1('projects', () => (this.projects = v))),
			app.tasks.observeTaskCounts().subscribe((v) => this.got1('taskCounts', () => (this.taskCounts = v))),
			app.notes.observeNoteCounts().subscribe((v) => this.got1('noteCounts', () => (this.noteCounts = v)))
		);
	}

	dispose() {
		this.stops.forEach((s) => s());
	}

	/** The section shown: the spaces count what it has. */
	setSection(section: Section) {
		if (section === this.section) return;
		this.section = section;
		this.recompute();
	}

	async addSpace(name: string, palette: number): Promise<SpaceId | null> {
		const r = await this.app.spaces.add(name, palette);
		return r.kind === 'added' ? r.space.id : null;
	}

	private got1(key: keyof ShellViewModel['got'], assign: () => void) {
		assign();
		this.got[key] = true;
		this.recompute();
	}

	private set(patch: Partial<ShellUiState>) {
		this.uiState = { ...this.uiState, ...patch };
	}

	private recompute() {
		if (!Object.values(this.got).every(Boolean)) return;
		const counts: Record<Section, number> = { tasks: 0, notes: 0, lists: 0, bookmarks: 0 };
		const bySpace = new Map<string, number>();
		const byProject = new Map<string, number>();
		const count = (space: string, project: string | null, n: number) => {
			bySpace.set(space, (bySpace.get(space) ?? 0) + n);
			if (project) byProject.set(project, (byProject.get(project) ?? 0) + n);
		};
		for (const c of this.taskCounts) {
			counts.tasks += c.count;
			if (this.section === 'tasks') count(c.space, c.project, c.count);
		}
		const wanted = this.section === 'tasks' ? null : NOTE_TYPE[this.section];
		for (const c of this.noteCounts) {
			if (c.type === 'note') counts.notes += c.count;
			else if (c.type === 'list') counts.lists += c.count;
			else if (c.type === 'bookmark') counts.bookmarks += c.count;
			if (wanted && c.type === wanted) count(c.space, c.project, c.count);
		}
		const s = this.settings;
		this.uiState = {
			...this.uiState,
			loaded: true,
			settings: s,
			userName: [s.firstName, s.lastName].filter(Boolean).join(' '),
			initials: initialsOf(s),
			counts,
			allCount: this.section === 'tasks' ? counts.tasks : counts[this.section],
			spaces: this.spaces.map((space) => ({
				space,
				count: bySpace.get(space.id) ?? 0,
				projects: this.projects
					.filter((p) => p.space === space.id)
					.map((p) => ({ id: p.id, name: p.name, count: byProject.get(p.id) ?? 0 }))
			}))
		};
	}
}
