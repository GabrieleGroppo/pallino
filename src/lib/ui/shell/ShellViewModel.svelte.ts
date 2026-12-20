import type { AppContainer } from '$lib/app/AppContainer';
import type { ProjectId, SpaceId } from '$lib/data/ids';
import type { NoteCount } from '$lib/data/notes/Note';
import type { Project } from '$lib/data/projects/Project';
import { initialsOf, type AppSettings, DEFAULT_SETTINGS } from '$lib/data/settings/AppSettings';
import { loadTaskCore } from '$lib/logic/core/sharedCore';
import type { SearchType } from '$lib/logic/search/Search';
import type { Space } from '$lib/data/spaces/Space';
import type { TaskCount } from '$lib/data/tasks/Task';
import type { Section } from '$lib/ui/navigation';

export interface SidebarProject {
	id: ProjectId;
	name: string;
	/** Its icon's key ("book"…), empty for none: Project.icon. */
	icon: string;
	count: number;
}

export interface SidebarSpace {
	space: Space;
	/** What the section shown has in it. */
	count: number;
	/** Its open tasks and its notes, whatever is shown. */
	counts: Record<Section, number>;
	projects: SidebarProject[];
	/** What the section shown has in none of its projects. */
	inbox: number;
}

export interface ShellUiState {
	loaded: boolean;
	/** 'memory' when the browser can't keep the data (a private window). */
	storage: 'opfs-sahpool' | 'memory' | null;
	error: string | null;
	settings: AppSettings;
	userName: string;
	initials: string;
	/** Open tasks; notes out of the archive. */
	counts: Record<Section, number>;
	/** The spaces with what the section shown has in each. */
	spaces: SidebarSpace[];
	allCount: number;
	/** Pallino Cloud, in a word under the name: null when signed out. */
	cloud: string | null;
}

/** The frame of every screen: who the user is, the sections and the spaces with their counts. */
export class ShellViewModel {
	/** Search filters follow the user between pages during this visit. */
	searchType = $state<SearchType>('all');
	searchSpace = $state<SpaceId | null>(null);

	uiState = $state.raw<ShellUiState>({
		loaded: false,
		storage: null,
		error: null,
		settings: DEFAULT_SETTINGS,
		userName: '',
		initials: '?',
		counts: { tasks: 0, notes: 0 },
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
	private got = { core: false, taskCounts: false, noteCounts: false, spaces: false, projects: false, settings: false };
	private readonly stops: (() => void)[] = [];

	constructor(private readonly app: AppContainer) {
		app.ready.then(
			(info) => this.set({ storage: info.storage }),
			(e) => this.set({ error: String(e?.message ?? e) })
		);
		// the shared task core loads with the database: the screens compute with it from their first frame
		loadTaskCore().then(
			() => this.got1('core', () => {}),
			() => this.set({ error: 'the task engine did not load (check the connection, then reload)' })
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
		const counts: Record<Section, number> = { tasks: 0, notes: 0 };
		const bySpace = new Map<string, Record<Section, number>>();
		const byProject = new Map<string, number>();
		const inbox = new Map<string, number>();
		const count = (section: Section, space: string, project: string | null, n: number) => {
			counts[section] += n;
			const of = bySpace.get(space) ?? { tasks: 0, notes: 0 };
			of[section] += n;
			bySpace.set(space, of);
			if (section !== this.section) return;
			if (project) byProject.set(project, (byProject.get(project) ?? 0) + n);
			else inbox.set(space, (inbox.get(space) ?? 0) + n);
		};
		for (const c of this.taskCounts) count('tasks', c.space, c.project, c.count);
		// the templates have their library: they aren't notes to count
		for (const c of this.noteCounts) count('notes', c.space, c.project, c.count);
		const s = this.settings;
		this.uiState = {
			...this.uiState,
			loaded: true,
			settings: s,
			userName: [s.firstName, s.lastName].filter(Boolean).join(' '),
			initials: initialsOf(s),
			counts,
			allCount: counts[this.section],
			spaces: this.spaces.map((space) => ({
				space,
				count: bySpace.get(space.id)?.[this.section] ?? 0,
				counts: bySpace.get(space.id) ?? { tasks: 0, notes: 0 },
				projects: this.projects
					.filter((p) => p.space === space.id)
					.map((p) => ({ id: p.id, name: p.name, icon: p.icon, count: byProject.get(p.id) ?? 0 })),
				inbox: inbox.get(space.id) ?? 0
			}))
		};
	}
}
