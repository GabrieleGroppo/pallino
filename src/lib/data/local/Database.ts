import type { ChangeHint, Changed, OpenResult, QueryResult, Request, Response, SqlValue, Statement, TxResult, WorkerMessage } from './protocol';
import DbWorker from './db.worker?worker';

/*
 * The page's side of the database (docs/WEB.md §3, "Più schede"). opfs-sahpool lets one connection in at a time, so
 * one tab is the leader: it holds a Web Lock, runs the worker (and, later, sync and SSE), and answers the other tabs
 * over a BroadcastChannel. When the leader goes (its tab closes), the lock passes to another tab, which starts the
 * worker and says so; the other tabs send again what wasn't answered.
 */

const LOCK = 'pallino-db-leader';
const CHANNEL = 'pallino-db';

type ChannelMessage =
	| { type: 'req'; from: string; id: number; request: Request }
	| { type: 'res'; to: string; id: number; ok: boolean; result?: unknown; error?: string }
	| { type: 'leader'; tab: string }
	| { type: 'hello'; tab: string }
	| Changed;

interface Pending {
	request: Request;
	resolve: (v: unknown) => void;
	reject: (e: Error) => void;
}

export type ChangeListener = (tables: Set<string>, hints: ChangeHint[] | undefined) => void;

export class Database {
	readonly tab = typeof crypto !== 'undefined' && 'randomUUID' in crypto ? crypto.randomUUID() : String(Math.random());
	private worker: Worker | null = null;
	private channel: BroadcastChannel | null = null;
	private leader = false;
	private leaderKnown = false;
	private nextId = 1;
	private readonly pending = new Map<number, Pending>();
	/** The worker's ids for the requests other tabs sent through this one, when it leads. */
	private readonly relayed = new Map<number, { from: string; id: number }>();
	private readonly listeners = new Set<ChangeListener>();
	private readonly leaderListeners = new Set<() => void>();
	private openInfo: Promise<OpenResult>;

	constructor() {
		if (typeof BroadcastChannel !== 'undefined') {
			this.channel = new BroadcastChannel(CHANNEL);
			this.channel.onmessage = (e: MessageEvent<ChannelMessage>) => this.onChannel(e.data);
		}
		const locks = typeof navigator !== 'undefined' ? navigator.locks : undefined;
		if (locks && this.channel) {
			// the lock is held as long as this tab lives: the promise never settles
			void locks.request(LOCK, () => {
				this.becomeLeader();
				return new Promise<void>(() => {});
			});
			this.channel.postMessage({ type: 'hello', tab: this.tab } satisfies ChannelMessage);
		} else this.becomeLeader();
		this.openInfo = this.send({ op: 'open' }) as Promise<OpenResult>;
	}

	/** Whether this tab runs the worker (and so, later, sync and push). */
	get isLeader(): boolean {
		return this.leader;
	}

	/** Called once when this tab becomes the leader (at once if it is): what only one tab runs starts there. */
	onLeader(listener: () => void): () => void {
		if (this.leader) queueMicrotask(listener);
		else this.leaderListeners.add(listener);
		return () => this.leaderListeners.delete(listener);
	}

	/** Where the data is kept and whether it was made just now. */
	info(): Promise<OpenResult> {
		return this.openInfo;
	}

	async query(sql: string, bind?: SqlValue[]): Promise<QueryResult> {
		return (await this.send({ op: 'query', sql, bind })) as QueryResult;
	}

	/** Rows as objects, by column name: for the small queries where that reads better. */
	async rows<T = Record<string, SqlValue>>(sql: string, bind?: SqlValue[]): Promise<T[]> {
		const r = await this.query(sql, bind);
		return r.rows.map((row) => Object.fromEntries(r.columns.map((c, i) => [c, row[i]])) as T);
	}

	/** Runs [statements] in one transaction: all or nothing. [hints] say which rows changed, for the observers. */
	async transaction(statements: Statement[], hints?: ChangeHint[]): Promise<TxResult> {
		if (statements.length === 0) return { changes: 0 };
		return (await this.send({ op: 'tx', statements, hints })) as TxResult;
	}

	/** A call of the sync's store, in the worker (one transaction). */
	async syncCall(call: string, args: unknown[]): Promise<unknown> {
		return this.send({ op: 'sync', call, args });
	}

	/** The database file, for a copy. */
	async exportFile(): Promise<Uint8Array> {
		return (await this.send({ op: 'export' })) as Uint8Array;
	}

	/** Called after every transaction, in this tab or another, with the tables it wrote. */
	onChange(listener: ChangeListener): () => void {
		this.listeners.add(listener);
		return () => this.listeners.delete(listener);
	}

	private becomeLeader() {
		this.leader = true;
		this.leaderKnown = true;
		this.worker = new DbWorker();
		this.worker.onmessage = (e: MessageEvent<WorkerMessage>) => this.onWorker(e.data);
		// what was sent to the old leader and not answered goes to the worker now
		for (const [id, p] of this.pending) this.worker.postMessage({ id, request: p.request });
		this.channel?.postMessage({ type: 'leader', tab: this.tab } satisfies ChannelMessage);
		for (const l of this.leaderListeners) queueMicrotask(l);
		this.leaderListeners.clear();
	}

	private send(request: Request): Promise<unknown> {
		const id = this.nextId++;
		return new Promise((resolve, reject) => {
			this.pending.set(id, { request, resolve, reject });
			if (this.leader) this.worker!.postMessage({ id, request });
			else if (this.leaderKnown) this.channel!.postMessage({ type: 'req', from: this.tab, id, request } satisfies ChannelMessage);
			// else: waits for a leader to say it is there
		});
	}

	private settle(id: number, ok: boolean, result: unknown, error?: string) {
		const p = this.pending.get(id);
		if (!p) return;
		this.pending.delete(id);
		if (ok) p.resolve(result);
		else p.reject(new Error(error));
	}

	private onWorker(m: WorkerMessage) {
		if ('type' in m) {
			this.notify(m);
			this.channel?.postMessage(m);
			return;
		}
		const r = m as Response;
		const relay = this.relayed.get(r.id);
		if (relay) {
			this.relayed.delete(r.id);
			this.channel?.postMessage({
				type: 'res',
				to: relay.from,
				id: relay.id,
				ok: r.ok,
				result: r.ok ? r.result : undefined,
				error: r.ok ? undefined : r.error
			} satisfies ChannelMessage);
		} else this.settle(r.id, r.ok, r.ok ? r.result : undefined, r.ok ? undefined : r.error);
	}

	private onChannel(m: ChannelMessage) {
		switch (m.type) {
			case 'req':
				if (!this.leader) return;
				{
					const id = this.nextId++;
					this.relayed.set(id, { from: m.from, id: m.id });
					this.worker!.postMessage({ id, request: m.request });
				}
				break;
			case 'res':
				if (m.to === this.tab) this.settle(m.id, m.ok, m.result, m.error);
				break;
			case 'hello':
				if (this.leader) this.channel!.postMessage({ type: 'leader', tab: this.tab } satisfies ChannelMessage);
				break;
			case 'leader':
				if (this.leader) return;
				this.leaderKnown = true;
				for (const [id, p] of this.pending) this.channel!.postMessage({ type: 'req', from: this.tab, id, request: p.request } satisfies ChannelMessage);
				break;
			case 'changed':
				this.notify(m);
				break;
		}
	}

	private notify(m: Changed) {
		const tables = new Set(m.tables);
		for (const l of this.listeners) l(tables, m.hints);
	}
}

let instance: Database | null = null;

/** The one database client of this tab. */
export function database(): Database {
	instance ??= new Database();
	return instance;
}
