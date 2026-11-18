/// <reference lib="webworker" />
import sqlite3InitModule, { type Database, type PreparedStatement, type Sqlite3Static } from '@sqlite.org/sqlite-wasm';
import type { ChangeHint, OpenResult, Request, SqlValue, Statement, TxResult, WorkerMessage } from './protocol';
import { prepare } from './schema';
import { SqliteSyncStore } from '$lib/data/sync/local/SqliteSyncStore';
import { SCHEMA_VERSION } from './schema.generated';

/*
 * The database worker: the only place SQLite is opened (VFS opfs-sahpool: no COOP/COEP headers needed, a file that
 * survives reloads). It runs in the leader tab only (Database.ts): opfs-sahpool takes one connection at a time.
 */

declare const self: DedicatedWorkerGlobalScope;

let sqlite3: Sqlite3Static;
let db: Database;
/** The one opening: every message waits on the same one, so the pool is installed once. */
let opening: Promise<OpenResult> | null = null;
const statements = new Map<string, PreparedStatement>();
let syncStore: SqliteSyncStore | null = null;

function post(message: WorkerMessage) {
	self.postMessage(message);
}

async function openPool(): Promise<Database | null> {
	// the previous leader's worker may still hold the files for a moment after its tab closed
	for (let attempt = 0; attempt < 12; attempt++) {
		try {
			const pool = await sqlite3.installOpfsSAHPoolVfs({
				name: 'pallino',
				directory: '.pallino-db',
				initialCapacity: 6,
				// a failure must never take the stored files with it; a retry must really try again
				preserveOnInitFailure: true,
				forceReinitIfPreviouslyFailed: attempt > 0
			} as Parameters<Sqlite3Static['installOpfsSAHPoolVfs']>[0]);
			return new pool.OpfsSAHPoolDb('/pallino.sqlite3');
		} catch (e) {
			const message = String((e as Error)?.message ?? e);
			// no OPFS at all (an old browser, a private window): no point in waiting
			if (/not available|missing|unsupported|SecurityError|navigator\.storage/i.test(message) && attempt > 0) break;
			await new Promise((r) => setTimeout(r, 150 * (attempt + 1)));
		}
	}
	return null;
}

function open(): Promise<OpenResult> {
	opening ??= openOnce();
	return opening;
}

async function openOnce(): Promise<OpenResult> {
	sqlite3 = await sqlite3InitModule();
	const persistent = await openPool();
	db = persistent ?? new sqlite3.oo1.DB(':memory:', 'ct');
	db.exec('PRAGMA cache_size = -16000;');
	const { created } = prepare(db);
	return { storage: persistent ? 'opfs-sahpool' : 'memory', version: SCHEMA_VERSION, sqlite: sqlite3.version.libVersion, created };
}

function query(sql: string, bind?: SqlValue[]) {
	const rows: SqlValue[][] = [];
	const columns: string[] = [];
	db.exec({ sql, bind: bind as never, rowMode: 'array', resultRows: rows as never, columnNames: columns });
	return { columns, rows };
}

const WRITE_RE = /^\s*(?:INSERT(?:\s+OR\s+\w+)?\s+INTO|REPLACE\s+INTO|UPDATE(?:\s+OR\s+\w+)?|DELETE\s+FROM)\s+[`"]?(\w+)/i;

function prepared(sql: string): PreparedStatement {
	let s = statements.get(sql);
	if (!s) {
		s = db.prepare(sql);
		// a cache for the statements a write repeats (thousands in an import), not for every one ever seen
		if (statements.size > 200) {
			for (const old of statements.values()) old.finalize();
			statements.clear();
		}
		statements.set(sql, s);
	}
	return s;
}

function transaction(list: Statement[], hints?: ChangeHint[]): TxResult {
	const tables = new Set<string>();
	let changes = 0;
	db.transaction(() => {
		for (const st of list) {
			const table = WRITE_RE.exec(st.sql)?.[1]?.toLowerCase();
			// temp.sync_quiet is no table anyone observes
			if (table && table !== 'temp') tables.add(table);
			if (st.bind && st.bind.length > 0) {
				const s = prepared(st.sql);
				try {
					s.bind(st.bind as never);
					s.step();
				} finally {
					s.reset(true);
				}
			} else db.exec(st.sql);
			changes += db.changes();
		}
	});
	if (tables.size > 0) post({ type: 'changed', tables: [...tables], hints });
	return { changes };
}

/** The calls the page may make of the sync's store; what the account sends is applied quietly. */
const SYNC_CALLS = new Set([
	'account',
	'cursor',
	'initialized',
	'epoch',
	'pending',
	'state',
	'sharing',
	'reset',
	'startKinds',
	'declarePictures',
	'forAccount',
	'forget',
	'readSpaces',
	'assignSpaces',
	'prepareProjects',
	'prepareNotes',
	'prepareTasks',
	'apply'
]);

function sync(call: string, args: unknown[]): unknown {
	if (!SYNC_CALLS.has(call)) throw new Error(`No sync call ${call}`);
	syncStore ??= new SqliteSyncStore(db);
	const { value, tables } = syncStore.transaction(() => (syncStore![call as 'state'] as (...a: unknown[]) => unknown)(...args), call === 'apply');
	if (tables.length > 0) post({ type: 'changed', tables });
	return value;
}

self.onmessage = async (e: MessageEvent<{ id: number; request: Request }>) => {
	const { id, request } = e.data;
	try {
		let result: unknown;
		if (request.op === 'open') result = await open();
		else {
			await open();
			switch (request.op) {
				case 'query':
					result = query(request.sql, request.bind);
					break;
				case 'tx':
					result = transaction(request.statements, request.hints);
					break;
				case 'export':
					result = sqlite3.capi.sqlite3_js_db_export(db);
					break;
				case 'sync':
					result = sync(request.call, request.args);
					break;
			}
		}
		post({ id, ok: true, result });
	} catch (err) {
		post({ id, ok: false, error: String((err as Error)?.message ?? err) });
	}
};
