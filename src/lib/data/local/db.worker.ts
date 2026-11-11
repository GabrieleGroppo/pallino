/// <reference lib="webworker" />
import sqlite3InitModule, { type Database, type PreparedStatement, type Sqlite3Static } from '@sqlite.org/sqlite-wasm';
import { MIGRATIONS } from './migrations';
import type { ChangeHint, OpenResult, Request, SqlValue, Statement, TxResult, WorkerMessage } from './protocol';
import { IDENTITY_HASH, SCHEMA_VERSION, SETUP, TABLES } from './schema.generated';
import { addFunctions, dropSearchIndex, indexNotes, prepareSearchIndex, searchIndexComplete, setUpWebSchema } from './webSchema';

/*
 * The database worker: the only place SQLite is opened (VFS opfs-sahpool: no COOP/COEP headers needed, a file that
 * survives reloads). It runs in the leader tab only (Database.ts): opfs-sahpool takes one connection at a time.
 */

declare const self: DedicatedWorkerGlobalScope;

/** After opening, the first screen's queries go first; then the search index is made, a few milliseconds at a time. */
const INDEX_AFTER_MS = 3000;
const INDEX_STEP_MS = 8;

let sqlite3: Sqlite3Static;
let db: Database;
/** The one opening: every message waits on the same one, so the pool is installed once. */
let opening: Promise<OpenResult> | null = null;
const statements = new Map<string, PreparedStatement>();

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
	// recursive triggers: a note replaced (INSERT OR REPLACE) leaves the search index through its delete trigger too
	db.exec('PRAGMA foreign_keys = OFF; PRAGMA temp_store = MEMORY; PRAGMA cache_size = -16000; PRAGMA recursive_triggers = ON;');
	addFunctions(db);
	const version = Number(db.selectValue('PRAGMA user_version') ?? 0);
	let created = false;
	let migrated = false;
	if (version === 0) {
		created = true;
		db.transaction(() => {
			for (const t of TABLES) {
				db.exec(t.create);
				for (const i of t.indices) db.exec(i);
			}
			for (const q of SETUP) db.exec(q);
			db.exec(`PRAGMA user_version = ${SCHEMA_VERSION}`);
		});
	} else if (version < SCHEMA_VERSION) {
		// Room's migrations, one version at a time, as the app runs them
		migrated = true;
		db.transaction(() => {
			for (let v = version; v < SCHEMA_VERSION; v++) {
				const step = MIGRATIONS[v];
				if (!step) throw new Error(`No migration from database version ${v}`);
				for (const sql of step) db.exec(sql);
			}
			db.exec(`INSERT OR REPLACE INTO room_master_table (id, identity_hash) VALUES (42, '${IDENTITY_HASH}')`);
			db.exec(`PRAGMA user_version = ${SCHEMA_VERSION}`);
		});
	} else if (version > SCHEMA_VERSION) {
		throw new Error(`The data here is from a newer Pallino (database ${version}, this one knows ${SCHEMA_VERSION}): reload to update.`);
	}
	setUpWebSchema(db, migrated);
	prepareSearch();
	return { storage: persistent ? 'opfs-sahpool' : 'memory', version: SCHEMA_VERSION, sqlite: sqlite3.version.libVersion, created };
}

/** Which making of the search index is the current one: one started again (after a big write) ends the one before. */
let indexing = 0;

/**
 * The search index as it should be; when it has to be made, a few notes at a time, [delay] ms from now (at opening,
 * after the first screen's queries).
 */
function prepareSearch(delay = INDEX_AFTER_MS) {
	const mine = ++indexing;
	let after = 0;
	const step = () => {
		if (mine !== indexing) return;
		try {
			const last = indexNotes(db, after, INDEX_STEP_MS);
			if (last == null) return;
			after = last;
			// the messages that came meanwhile are answered before the next step
			setTimeout(step, 0);
		} catch (e) {
			// searches go on reading the texts; the next start tries again
			console.error('Pallino: the search index could not be made', e);
		}
	};
	const start = () => {
		if (mine !== indexing) return;
		try {
			if (prepareSearchIndex(db)) step();
		} catch (e) {
			console.error('Pallino: the search index could not be made', e);
		}
	};
	// a complete index only needs its triggers there, at once; making one (a change to the schema, then every note)
	// waits until the first screen's queries are answered
	if (searchIndexComplete(db)) start();
	else setTimeout(start, delay);
}

function query(sql: string, bind?: SqlValue[]) {
	const rows: SqlValue[][] = [];
	const columns: string[] = [];
	db.exec({ sql, bind: bind as never, rowMode: 'array', resultRows: rows as never, columnNames: columns });
	return { columns, rows };
}

const WRITE_RE = /^\s*(?:INSERT(?:\s+OR\s+\w+)?\s+INTO|REPLACE\s+INTO|UPDATE(?:\s+OR\s+\w+)?|DELETE\s+FROM)\s+[`"]?(\w+)/i;

/**
 * A write of this many notes, or one that empties the notes (a restore, erasing everything), leaves the search index
 * aside: indexing each note inside the write would make it several times slower. The index is made again after it,
 * a few notes at a time, while searches read the texts.
 */
const BULK_NOTES = 200;
const ALL_NOTES_RE = /^\s*DELETE\s+FROM\s+[`"]?notes[`"]?\s*$/i;

function bulkNotes(list: Statement[]): boolean {
	let notes = 0;
	for (const st of list) {
		if (ALL_NOTES_RE.test(st.sql)) return true;
		if (WRITE_RE.exec(st.sql)?.[1]?.toLowerCase() === 'notes' && ++notes >= BULK_NOTES) return true;
	}
	return false;
}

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
	const bulk = bulkNotes(list);
	if (bulk) {
		indexing++;
		dropSearchIndex(db);
	}
	try {
		runTransaction(list, tables, (n) => (changes += n));
	} finally {
		if (bulk) prepareSearch(0);
	}
	if (tables.size > 0) post({ type: 'changed', tables: [...tables], hints });
	return { changes };
}

function runTransaction(list: Statement[], tables: Set<string>, changed: (n: number) => void) {
	db.transaction(() => {
		for (const st of list) {
			const table = WRITE_RE.exec(st.sql)?.[1];
			if (table) tables.add(table.toLowerCase());
			if (st.bind && st.bind.length > 0) {
				const s = prepared(st.sql);
				try {
					s.bind(st.bind as never);
					s.step();
				} finally {
					s.reset(true);
				}
			} else db.exec(st.sql);
			changed(db.changes());
		}
	});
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
			}
		}
		post({ id, ok: true, result });
	} catch (err) {
		post({ id, ok: false, error: String((err as Error)?.message ?? err) });
	}
};
