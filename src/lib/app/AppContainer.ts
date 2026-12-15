import type { AttachmentRepository } from '$lib/data/attachments/AttachmentRepository';
import { BrowserAttachmentRepository } from '$lib/data/attachments/local/BrowserAttachmentRepository';
import type { PomodoroRepository } from '$lib/data/focus/PomodoroRepository';
import { BrowserPomodoroRepository } from '$lib/data/focus/local/BrowserPomodoroRepository';
import { database, type Database } from '$lib/data/local/Database';
import { LocalStore } from '$lib/data/local/LocalStore';
import type { NoteRepository } from '$lib/data/notes/NoteRepository';
import { SqliteNoteRepository } from '$lib/data/notes/local/SqliteNoteRepository';
import type { PlaceRepository } from '$lib/data/places/PlaceRepository';
import { SqlitePlaceRepository } from '$lib/data/places/local/SqlitePlaceRepository';
import type { ProjectRepository } from '$lib/data/projects/ProjectRepository';
import { SqliteProjectRepository } from '$lib/data/projects/local/SqliteProjectRepository';
import type { SettingsRepository } from '$lib/data/settings/SettingsRepository';
import { SqliteSettingsRepository } from '$lib/data/settings/local/SqliteSettingsRepository';
import type { SpaceRepository } from '$lib/data/spaces/SpaceRepository';
import { SqliteSpaceRepository, spaceStatements } from '$lib/data/spaces/local/SqliteSpaceRepository';
import type { TaskRepository } from '$lib/data/tasks/TaskRepository';
import { SqliteTaskRepository } from '$lib/data/tasks/local/SqliteTaskRepository';
import { dayClock, systemClock, type Clock } from '$lib/data/time/Clock';
import type { TransferRepository } from '$lib/data/transfer/TransferRepository';
import { SqliteTransferRepository } from '$lib/data/transfer/local/SqliteTransferRepository';
import type { TrashRepository } from '$lib/data/trash/TrashRepository';
import { SqliteTrashRepository } from '$lib/data/trash/local/SqliteTrashRepository';
import { newSpaceId } from '$lib/data/ids';
import type { OpenResult } from '$lib/data/local/protocol';
import { parseIsoDate } from '$lib/logic/time';
import { cloudContainer, type CloudContainer } from './CloudContainer';
import { BrowserAiKeyStore, type AiKeyStore } from '$lib/data/ai/AiKey';
import type { TidyTask } from '$lib/data/ai/TidyTask';

/**
 * One instance of each repository, the clock and the database, wired once (PallinoApp/AppContainer on Android).
 * ViewModels get what they need from here; nobody else builds a repository.
 */
export interface AppContainer {
	db: Database;
	clock: Clock;
	tasks: TaskRepository;
	notes: NoteRepository;
	spaces: SpaceRepository;
	projects: ProjectRepository;
	places: PlaceRepository;
	settings: SettingsRepository;
	trash: TrashRepository;
	transfer: TransferRepository;
	/** The pictures added to the notes in this browser. */
	attachments: AttachmentRepository;
	/** The pomodoro going on this computer. */
	pomodoro: PomodoroRepository;
	/** Pallino Cloud: the account, the sync, sharing, the versions of notes. */
	cloud: CloudContainer;
	/** The Google AI Studio key, in this browser only. */
	aiKey: AiKeyStore;
	/** Tidy: AI puts a task written on Add in order and in its place, with that key. Loaded the first time it is asked. */
	tidy(): Promise<TidyTask>;
	/** Where the data is kept, once the database is open. */
	ready: Promise<OpenResult>;
}

/** A fixed day for the demo and the tests: `?today=2026-11-04`, kept for the tab. */
function clockFromUrl(): Clock {
	try {
		const param = new URL(location.href).searchParams.get('today');
		if (param) sessionStorage.setItem('pallino.today', param);
		const day = parseIsoDate(param ?? sessionStorage.getItem('pallino.today'));
		if (day != null) return dayClock(day);
	} catch {
		// no storage (a private window): the real day
	}
	return systemClock;
}

let container: AppContainer | null = null;

export function app(): AppContainer {
	if (container) return container;
	const db = database();
	const clock = clockFromUrl();
	const store = new LocalStore(db, clock);
	const projects = new SqliteProjectRepository(store);
	const spaces = new SqliteSpaceRepository(store);
	const notes = new SqliteNoteRepository(store, projects);
	const trash = new SqliteTrashRepository(store);
	const ready = (async () => {
		const info = await db.info();
		// a new start: Personal alone, as on the phone
		const { rows } = await db.query('SELECT COUNT(*) FROM spaces');
		if (Number(rows[0][0]) === 0) await db.transaction(spaceStatements({ id: newSpaceId(), name: 'Personal', palette: 1, prompt: '', people: [] }, 0));
		void trash.dropOld();
		// ask the browser to keep the data even when the disk fills up (docs/WEB.md §3)
		if (info.storage === 'opfs-sahpool') void navigator.storage?.persist?.().catch(() => false);
		return info;
	})();
	const settings = new SqliteSettingsRepository(store);
	const attachments = new BrowserAttachmentRepository(store);
	// what no note shows any more, once the app is at rest; one tab does it
	db.onLeader(() => void setTimeout(() => void attachments.forgetUnused().catch(() => 0), 30_000));
	const tasks = new SqliteTaskRepository(store, projects, spaces);
	notes.tasks = tasks;
	const aiKey = new BrowserAiKeyStore();
	// a key saved before AI was one choice (0.25): AI is in the cloud, as Tidy was
	void store.settings.current().then((rows) => {
		if (rows.aiMode == null && aiKey.load()) void settings.update((s) => ({ ...s, aiMode: 'Cloud' }));
	});
	let tidy: Promise<TidyTask> | undefined;
	container = {
		db,
		clock,
		tasks,
		notes,
		spaces,
		projects,
		places: new SqlitePlaceRepository(store),
		settings,
		trash,
		transfer: new SqliteTransferRepository(store, notes, projects, attachments),
		attachments,
		pomodoro: new BrowserPomodoroRepository(),
		cloud: cloudContainer(db, settings),
		aiKey,
		tidy: () => (tidy ??= import('$lib/data/ai/TidyTask').then(({ TidyTask }) => new TidyTask(aiKey, settings, spaces, projects, clock))),
		ready
	};
	return container;
}
