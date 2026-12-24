import type { AppContainer } from '$lib/app/AppContainer';
import type { SpaceId } from '$lib/data/ids';
import type { NoteCount } from '$lib/data/notes/Note';
import type { Project } from '$lib/data/projects/Project';
import { DEFAULT_SETTINGS, initialsOf, settingsFromRows, type AppSettings } from '$lib/data/settings/AppSettings';
import type { Space } from '$lib/data/spaces/Space';
import type { Task } from '$lib/data/tasks/Task';
import { loadTaskCore } from '$lib/logic/core/sharedCore';
import { EVERYWHERE, openIn, Pool, type PoolPlace, type PoolTag } from '$lib/logic/pool/Pool';
import { statsIn, type PoolStats } from '$lib/logic/pool/sections';
import { dayOfMoment, type LocalDateTime } from '$lib/logic/time';
import type { Section } from '$lib/ui/navigation';

/** What every screen is drawn from: the pool, who the user is, the time it is. One for the app's life. */
export class ShellViewModel {
	/** Everything there is to show has been read once. */
	loaded = $state(false);
	/** 'memory' when the browser can't keep the data (a private window). */
	storage = $state<'opfs-sahpool' | 'memory' | null>(null);
	error = $state<string | null>(null);
	/** The settings, as they are saved: the rows a screen keeps for itself too. */
	values = $state.raw<Record<string, string>>({});
	pool = $state.raw(new Pool());
	/** What of it is shown, from the page's address; it stays as it was on a page that says nothing of it. */
	place = $state.raw<PoolPlace>(EVERYWHERE);
	/** Pallino Cloud, in a word: null when signed out. */
	cloud = $state<string | null>(null);
	now = $state<LocalDateTime>(0);

	settings: AppSettings = $derived(this.loaded ? settingsFromRows(this.values) : DEFAULT_SETTINGS);
	today = $derived(dayOfMoment(this.now));
	initials = $derived(initialsOf(this.settings));
	/** Everything in numbers. */
	stats: PoolStats = $derived(statsIn(this.pool, this.today));
	private noteCounts = $state.raw<NoteCount[]>([]);

	private tasks: Task[] = [];
	private spaces: Space[] = [];
	private projects: Project[] = [];
	private firstName = '';
	private readonly waiting = new Set(['core', 'tasks', 'notes', 'spaces', 'projects', 'settings']);
	private readonly stops: (() => void)[] = [];

	constructor(app: AppContainer) {
		app.ready.then(
			(info) => (this.storage = info.storage),
			(e) => (this.error = String(e?.message ?? e))
		);
		// the shared task core loads with the database: the screens compute with it from their first frame
		loadTaskCore().then(
			() => this.got('core'),
			() => (this.error = 'the task engine did not load (check the connection, then reload)')
		);
		this.now = app.clock.now();
		const timer = setInterval(() => (this.now = app.clock.now()), 20_000);
		let signedIn: 'in' | 'out' | 'expired' = 'out';
		let word = 'Synced';
		const say = () => (this.cloud = signedIn === 'out' ? null : signedIn === 'expired' ? 'Sign in again' : word);
		this.stops.push(
			() => clearInterval(timer),
			app.cloud.observeAccount().subscribe((a) => {
				signedIn = a.kind === 'signedIn' ? 'in' : a.kind === 'expired' ? 'expired' : 'out';
				say();
			}),
			app.cloud.observeStatus().subscribe((st) => {
				word = st.phase === 'syncing' ? 'Syncing…' : st.phase !== 'failed' ? 'Synced' : st.error?.kind === 'unreachable' ? 'Offline: will sync' : 'Not synced';
				say();
			}),
			app.settings.observeValues().subscribe((v) => {
				this.values = v;
				this.got('settings');
			}),
			app.spaces.observeSpaces().subscribe((v) => {
				this.spaces = v;
				this.got('spaces');
			}),
			app.projects.observeProjects().subscribe((v) => {
				this.projects = v;
				this.got('projects');
			}),
			app.tasks.observeTasks().subscribe((v) => {
				this.tasks = v;
				this.got('tasks');
			}),
			app.notes.observeNoteCounts().subscribe((v) => {
				this.noteCounts = v;
				this.got('notes');
			})
		);
	}

	dispose() {
		this.stops.forEach((s) => s());
	}

	/** How many tasks to do, or notes, are in [space], or in all of them. */
	countIn(section: Section, space: SpaceId | null): number {
		if (section === 'notes') return this.notesIn((c) => space == null || c.space === space);
		if (space == null) return this.stats.toDo;
		const s = this.stats.spaces.find((x) => x.space.id === space);
		return s ? s.all - s.done : 0;
	}

	/** And of those, the ones of a project. */
	countOf(section: Section, tag: PoolTag, { space }: PoolPlace): number {
		return section === 'tasks' ? openIn(tag, space) : this.notesIn((c) => (space == null || c.space === space) && tag.projects.some((p) => p.id === c.project));
	}

	private notesIn(of: (c: NoteCount) => boolean): number {
		return this.noteCounts.reduce((n, c) => n + (of(c) ? c.count : 0), 0);
	}

	private scheduled = false;
	private got(part: string) {
		this.waiting.delete(part);
		if (this.waiting.size > 0 || this.scheduled) return;
		// a burst of changes (a task and the project made for it) is one pool
		this.scheduled = true;
		queueMicrotask(() => {
			this.scheduled = false;
			const firstName = this.values.user_first ?? '';
			const { tasks, spaces, projects } = this.pool;
			if (!this.loaded || tasks !== this.tasks || spaces !== this.spaces || projects !== this.projects || firstName !== this.firstName) {
				this.firstName = firstName;
				this.pool = new Pool(this.spaces, this.projects, this.tasks, firstName);
			}
			this.loaded = true;
		});
	}
}
