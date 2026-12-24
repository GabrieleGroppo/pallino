import type { CloudAccount, CloudError } from '$lib/data/account/CloudAccount';
import { StateFlow, type Flow } from '$lib/data/Flow';
import type { SyncResult } from '$lib/data/sync/ContentSync';
import type { StreamEvent } from '$lib/data/sync/remote/EventStream';

/*
 * When this browser and its Pallino Cloud account are brought in step (the app's KeepInSync). The data here is what
 * the app works on: nothing waits for this. It runs in one tab, the one that holds the database (the leader); the
 * others hear how it goes and can ask it to sync now.
 *
 * - a change here goes a moment later (DEBOUNCE_MS: typing a name sends it once); a note's text rests a little more,
 *   and is tried again until it has gone;
 * - signing in syncs; so does the tab coming back to the front, the network coming back, and every PERIOD_MS;
 * - while signed in it listens to the account (SSE) and syncs when the account's head moves past the cursor;
 * - a sync that fails for want of the network is tried again, longer each time, up to MAX_RETRY_MS;
 * - one asked for while another runs follows it: the one running may have read past what it is asked for.
 * With nothing new, a sync is one small request that writes nothing.
 */

export type SyncPhase = 'off' | 'idle' | 'syncing' | 'failed';

export interface SyncStatus {
	phase: SyncPhase;
	/** When the last sync finished well (ms since the epoch). */
	lastSynced: number | null;
	/** Why the last one didn't, while it hasn't since. */
	error: CloudError | null;
	/** Listening to the account: a change elsewhere shows here at once. */
	live: boolean;
}

export const OFF: SyncStatus = { phase: 'off', lastSynced: null, error: null, live: false };

export interface KeepInSyncDeps {
	account: Flow<CloudAccount>;
	currentAccount: () => CloudAccount;
	sync: () => Promise<SyncResult>;
	pending: () => Promise<boolean>;
	cursor: () => Promise<number>;
	/** After a sync went well: the name in Profile and the account's, in step (SyncProfile). */
	afterSync?: () => Promise<void>;
	/** Listens to the account until [signal] aborts. */
	listen: (onEvent: (e: StreamEvent) => void, signal: AbortSignal) => Promise<void>;
	/** Called after each write to the database here, with the tables it wrote. */
	onLocalChange: (listener: (tables: Set<string>) => void) => () => void;
	/** The tab came to the front, the network came back. */
	onWake: (listener: () => void) => () => void;
	timers?: { set: (f: () => void, ms: number) => unknown; clear: (t: unknown) => void };
}

/** The tables whose changes the sync sends. */
const SYNCED_TABLES = ['spaces', 'projects', 'notes', 'note_bodies', 'note_tags', 'tasks', 'task_tags', 'task_reminders'];

export class KeepInSync {
	static readonly DEBOUNCE_MS = 2_000;
	/** A note's text rests 15 s (ContentSync.TEXT_QUIET_MS): tried again a little after. */
	static readonly REST_MS = 16_000;
	static readonly PERIOD_MS = 5 * 60_000;
	static readonly FIRST_RETRY_MS = 5_000;
	static readonly MAX_RETRY_MS = 5 * 60_000;
	static readonly FIRST_WAIT_MS = 2_000;
	static readonly MAX_WAIT_MS = 60_000;

	readonly status = new StateFlow<SyncStatus>(OFF, (a, b) => JSON.stringify(a) === JSON.stringify(b));
	private readonly stops: (() => void)[] = [];
	private signedIn = false;
	private debounce: unknown = null;
	private retry: unknown = null;
	private period: unknown = null;
	private retryMs = KeepInSync.FIRST_RETRY_MS;
	private listening: AbortController | null = null;
	private running: Promise<SyncResult> | null = null;
	/** The sync that follows the one running, for all who asked meanwhile. */
	private next: Promise<SyncResult> | null = null;
	private readonly timers: NonNullable<KeepInSyncDeps['timers']>;

	constructor(private readonly deps: KeepInSyncDeps) {
		this.timers = deps.timers ?? { set: (f, ms) => setTimeout(f, ms), clear: (t) => clearTimeout(t as number) };
	}

	start() {
		this.stops.push(
			this.deps.account.subscribe((a) => {
				const now = a.kind === 'signedIn';
				if (now === this.signedIn) return;
				this.signedIn = now;
				if (now) {
					this.set({ phase: 'idle', error: null });
					void this.runSync();
					this.listen();
					this.schedulePeriod();
				} else this.stopAll();
			}),
			this.deps.onLocalChange((tables) => {
				if (!this.signedIn || !SYNCED_TABLES.some((t) => tables.has(t))) return;
				this.later(KeepInSync.DEBOUNCE_MS);
			}),
			this.deps.onWake(() => {
				if (!this.signedIn) return;
				this.retryMs = KeepInSync.FIRST_RETRY_MS;
				void this.runSync();
				if (!this.listening) this.listen();
			})
		);
	}

	stop() {
		this.stopAll();
		this.stops.splice(0).forEach((s) => s());
	}

	/** A sync now, waiting for it (Sync now in Profile, a space just joined). */
	now(): Promise<SyncResult> {
		this.retryMs = KeepInSync.FIRST_RETRY_MS;
		return this.runSync();
	}

	private set(patch: Partial<SyncStatus>) {
		this.status.value = { ...this.status.value, ...patch };
	}

	private stopAll() {
		for (const t of [this.debounce, this.retry, this.period]) if (t != null) this.timers.clear(t);
		this.debounce = this.retry = this.period = null;
		this.listening?.abort();
		this.listening = null;
		this.status.value = OFF;
	}

	/** A sync [ms] from now, if by then something waits to go (what the sync itself wrote doesn't). */
	private later(ms: number) {
		if (this.debounce != null) this.timers.clear(this.debounce);
		this.debounce = this.timers.set(() => {
			this.debounce = null;
			void this.deps.pending().then((waiting) => (waiting ? this.runSync() : undefined));
		}, ms);
	}

	private schedulePeriod() {
		if (this.period != null) this.timers.clear(this.period);
		this.period = this.timers.set(() => {
			this.period = null;
			if (!this.signedIn) return;
			void this.runSync().finally(() => this.signedIn && this.schedulePeriod());
		}, KeepInSync.PERIOD_MS);
	}

	/** A sync that starts from now on: after the one running, if there is one (the app's takes its turn on a Mutex). */
	private runSync(): Promise<SyncResult> {
		if (this.running) {
			return (this.next ??= this.settled().then(() => {
				this.next = null;
				return this.runSync();
			}));
		}
		if (this.deps.currentAccount().kind !== 'signedIn') return Promise.resolve({ kind: 'notSignedIn' });
		this.set({ phase: 'syncing' });
		this.running = (async (): Promise<SyncResult> => {
			let result: SyncResult;
			try {
				result = await this.deps.sync();
			} catch (e) {
				console.error('Pallino: the sync failed', e);
				result = { kind: 'failed', error: { kind: 'rejected', status: 0, code: 'client', message: String((e as Error)?.message ?? e) } };
			}
			if (!this.signedIn) return result;
			if (result.kind === 'synced') {
				this.retryMs = KeepInSync.FIRST_RETRY_MS;
				if (this.retry != null) this.timers.clear(this.retry);
				this.retry = null;
				this.set({ phase: 'idle', lastSynced: Date.now(), error: null });
				try {
					await this.deps.afterSync?.();
				} catch {
					// the name is tried again at the next sync
				}
				// a note's text written moments ago rests before it goes
				if (await this.deps.pending()) this.later(KeepInSync.REST_MS);
			} else if (result.kind === 'failed') {
				this.set({ phase: 'failed', error: result.error });
				// an ended session waits for a sign-in; what the server refuses now it refuses again soon
				if (result.error.kind !== 'sessionEnded') {
					if (this.retry != null) this.timers.clear(this.retry);
					this.retry = this.timers.set(() => {
						this.retry = null;
						void this.runSync();
					}, this.retryMs);
					this.retryMs = Math.min(this.retryMs * 2, KeepInSync.MAX_RETRY_MS);
				}
			}
			return result;
		})().finally(() => {
			this.running = null;
		});
		return this.running;
	}

	/** Once the sync running, if there is one, has ended, well or not. */
	private settled(): Promise<unknown> {
		return this.running?.catch(() => undefined) ?? Promise.resolve();
	}

	/**
	 * Listens to the account while signed in: a revision past the cursor syncs. When the stream ends (the token's end)
	 * it starts again at once; when it is lost (no network) it waits, longer each time.
	 */
	private listen() {
		this.listening?.abort();
		const control = new AbortController();
		this.listening = control;
		void (async () => {
			let wait = KeepInSync.FIRST_WAIT_MS;
			while (!control.signal.aborted && this.signedIn) {
				let lost = false;
				await this.deps.listen((e) => {
					if (e.kind === 'open') {
						this.set({ live: true });
						wait = KeepInSync.FIRST_WAIT_MS;
						// whatever happened while it wasn't listening
						void this.runSync();
					} else if (e.kind === 'revision') {
						// the one running may bring it, or be past it already
						void this.settled()
							.then(() => this.deps.cursor())
							.then((c) => (e.revision > c ? this.runSync() : undefined));
					} else if (e.kind === 'lost') lost = true;
				}, control.signal);
				this.set({ live: false });
				if (control.signal.aborted) return;
				await new Promise((r) => this.timers.set(r as () => void, lost ? wait : KeepInSync.FIRST_WAIT_MS / 2));
				if (lost) wait = Math.min(wait * 2, KeepInSync.MAX_WAIT_MS);
			}
		})();
	}
}
