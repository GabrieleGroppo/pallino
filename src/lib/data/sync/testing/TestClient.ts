import type { Database } from '@sqlite.org/sqlite-wasm';
import { CloudSession, pageLock } from '$lib/data/account/CloudSession';
import { MemoryVault } from '$lib/data/account/SessionVault';
import type { CloudResult } from '$lib/data/account/CloudAccount';
import { CloudApi, type Registration } from '$lib/data/account/remote/CloudApi';
import { NOTE_SELECT, TASK_SELECT, insertNote, insertTask, noteFromRow, taskFromRow, updateNote, updateTask } from '$lib/data/local/codecs';
import type { Statement } from '$lib/data/local/protocol';
import { memoryDb, rows, run } from '$lib/data/local/testing/memoryDb';
import { newNoteId, newSpaceId, newTaskId, type SpaceId } from '$lib/data/ids';
import type { Note } from '$lib/data/notes/Note';
import { spaceStatements } from '$lib/data/spaces/local/SqliteSpaceRepository';
import { NO_HABIT, type Task } from '$lib/data/tasks/Task';
import { ContentSync, type SyncStorePort } from '../ContentSync';
import { SqliteSyncStore } from '../local/SqliteSyncStore';
import { SyncApi, type ServerCapabilities } from '../remote/SyncApi';
import { SharingApi } from '../remote/SharingApi';

/*
 * A browser for the tests: its own database in memory, its own session, the real engine, store and HTTP adapters,
 * against a Pallino Cloud given by its address. What the app does through repositories, it does with the same
 * statements (codecs), so the sync's marks are the app's.
 */

export function storePort(store: SqliteSyncStore): SyncStorePort {
	const call =
		<K extends keyof SyncStorePort>(name: K) =>
		async (...args: unknown[]) =>
			store.transaction(() => (store[name] as (...a: unknown[]) => unknown)(...args), name === 'apply').value;
	return new Proxy({} as SyncStorePort, { get: (_t, name: string) => call(name as keyof SyncStorePort) });
}

export class TestClient {
	readonly session: CloudSession;
	readonly api = new CloudApi();
	readonly syncApi = new SyncApi();
	readonly sharing = new SharingApi();
	readonly store: SqliteSyncStore;
	readonly sync: ContentSync;
	private capabilities: ServerCapabilities | null = null;
	/** The time the engine sees: moved on by the tests, so that a text doesn't have to rest for real. */
	clock = Date.now();

	private constructor(
		readonly server: string,
		readonly db: Database
	) {
		this.session = new CloudSession(this.api, new MemoryVault(), pageLock);
		this.store = new SqliteSyncStore(db);
		this.sync = new ContentSync(
			this.session,
			this.syncApi,
			storePort(this.store),
			async () => {
				if (!this.capabilities) {
					const r = await this.syncApi.capabilities(this.server);
					if (r.ok) this.capabilities = r.value;
				}
				return this.capabilities;
			},
			() => this.clock
		);
	}

	/** A new browser with a Personal space, as a first start makes it. */
	static async open(server: string): Promise<TestClient> {
		const c = new TestClient(server, await memoryDb());
		c.write(spaceStatements({ id: newSpaceId(), name: 'Personal', palette: 1, prompt: '', people: [] }, 0));
		return c;
	}

	write(statements: Statement[]) {
		run(this.db, statements as never);
	}

	rows<T = Record<string, unknown>>(sql: string, bind?: unknown[]): T[] {
		return rows<T>(this.db, sql, bind);
	}

	/** [call] again after a minute when the server's limit of 20 sign-ins a minute is reached. */
	private async patiently<T>(what: string, call: () => Promise<CloudResult<T>>): Promise<T> {
		let r = await call();
		if (!r.ok && r.error.kind === 'tooManyAttempts') {
			await new Promise((done) => setTimeout(done, 61_000));
			r = await call();
		}
		if (!r.ok) throw new Error(`${what}: ${JSON.stringify(r.error)}`);
		return r.value;
	}

	async register(r: Registration) {
		await this.patiently('register', () => this.api.register(this.server, r));
	}

	async signIn(login: string, password: string) {
		this.session.start(this.server, await this.patiently('login', () => this.api.login(this.server, login, password)));
	}

	/** Another browser of the same account, signed in with the same session (the server's limit counts sign-ins). */
	async another(): Promise<TestClient> {
		const c = await TestClient.open(this.server);
		const saved = (this.session as unknown as { vault: MemoryVault }).vault.load();
		if (!saved) throw new Error('not signed in');
		(c.session as unknown as { vault: MemoryVault }).vault.save(saved);
		c.session.profileSeen(saved.profile);
		return c;
	}

	/** A sync that must work; then the clock moves on past the text's rest, so the next one sends what is written. */
	async synced() {
		const r = await this.sync.sync();
		if (r.kind !== 'synced') throw new Error(`sync: ${JSON.stringify(r)}`);
		return r;
	}

	rest() {
		this.clock = Date.now() + 60_000;
	}

	spaces() {
		return this.rows<{ id: string; name: string; palette: number }>('SELECT id, name, palette FROM spaces ORDER BY position');
	}

	space(name: string): SpaceId {
		const s = this.spaces().find((x) => x.name === name);
		if (!s) throw new Error(`no space ${name}: ${JSON.stringify(this.spaces())}`);
		return s.id as SpaceId;
	}

	tasks(): Task[] {
		return (this.db.exec({ sql: `${TASK_SELECT} ORDER BY t.position`, rowMode: 'array', returnValue: 'resultRows' }) as never[]).map(taskFromRow);
	}

	notes(): Note[] {
		return (this.db.exec({ sql: `${NOTE_SELECT} ORDER BY n.position`, rowMode: 'array', returnValue: 'resultRows' }) as never[]).map(noteFromRow);
	}

	task(title: string): Task | undefined {
		return this.tasks().find((t) => t.title === title);
	}

	note(title: string): Note | undefined {
		return this.notes().find((n) => n.title === title);
	}

	addTask(space: SpaceId, title: string, more: Partial<Task> = {}): Task {
		const t: Task = {
			id: newTaskId(),
			space,
			title,
			desc: '',
			day: null,
			time: '',
			deadline: null,
			deadlineTime: '',
			prio: 4,
			durationMinutes: null,
			who: '',
			location: '',
			done: false,
			started: false,
			noteId: null,
			parentId: null,
			projectId: null,
			recurrence: null,
			habit: NO_HABIT,
			source: '',
			tags: [],
			reminders: [],
			...more
		};
		this.write(insertTask(t));
		return t;
	}

	addNote(space: SpaceId, title: string, body: string, more: Partial<Note> = {}): Note {
		const n: Note = {
			id: newNoteId(),
			space,
			title,
			body,
			pinned: false,
			tags: [],
			projectId: null,
			type: 'note',
			archived: false,
			createdAt: new Date().toISOString(),
			...more
		};
		this.write(insertNote(n));
		return n;
	}

	updateTask(t: Task) {
		this.write(updateTask(t));
	}

	updateNote(n: Note) {
		this.write(updateNote(n));
	}
}

let counter = 0;

/** A new account on [server], with a password long enough. */
export function someone(prefix = 'web'): Registration & { login: string } {
	const id = `${prefix}${Date.now().toString(36)}${(counter++).toString(36)}${Math.floor(Math.random() * 1e6).toString(36)}`;
	return { email: `${id}@example.com`, firstName: prefix, lastName: 'Test', password: 'a long and unique test passphrase', username: id, login: id };
}
